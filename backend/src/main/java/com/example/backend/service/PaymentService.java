package com.example.backend.service;

import com.example.backend.client.TossPaymentsClient;
import com.example.backend.model.dto.SubscriptionResponseDto;
import com.example.backend.model.dto.participation.ParticipationResponseDto;
import com.example.backend.model.dto.payment.*;
import com.example.backend.model.entity.*;
import com.example.backend.model.enums.*;
import com.example.backend.model.repository.MemberRepository;
import com.example.backend.model.repository.PaymentRepository;
import com.example.backend.model.repository.SubscriptionPlanRepository;
import com.example.backend.model.repository.SubscriptionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PaymentService {

    private static final String SUBSCRIPTION_ORDER_PREFIX = "SUB_";
    private static final String PARTICIPATION_ORDER_PREFIX = "PART_";
    private static final String PARTICIPATION_ORDER_NAME = "미팅 참가비";

    private final PaymentRepository paymentRepository;
    private final SubscriptionPlanRepository subscriptionPlanRepository;
    private final MemberRepository memberRepository;
    private final SubscriptionService subscriptionService;
    private final SubscriptionRepository subscriptionRepository;
    private final TossPaymentsClient tossPaymentsClient;
    private static final Set<PaymentStatus> HISTORY_STATUSES = Set.of(PaymentStatus.PAID, PaymentStatus.REFUNDED, PaymentStatus.SETTLED);
    private final HostService hostService;
    private final ParticipationService participationService;

    @Transactional
    public PaymentOrderResponseDto createSubscriptionOrder(Long memberId, Long planId) {
        // 1. 상품 존재 확인
        SubscriptionPlan plan = subscriptionPlanRepository.findById(planId)
                .filter(SubscriptionPlan::isActive)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "판매 중인 상품이 아닙니다."));

        // 1-2. 여성 회원은 Basic 주문을 막음(평생 무료)
        if (plan.getPlanType() == PlanType.BASIC && subscriptionService.isFreeBasicTarget(memberId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "여성 회원은 BASIC이 무료 적용 되어있습니다.");
        }

        // 2. 중복 결제 방지
        if (subscriptionService.hasActiveSubscription(memberId, plan.getPlanType())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 이용중인 상품입니다.");
        }

        // 호스트 결제일 경우, 호스트 결제 가능 상태인지 확인
        if(plan.getPlanType() == PlanType.HOST) {
            hostService.validatePayable(memberId);
        }

        // 3. 주문 생성
        Member member = memberRepository.getReferenceById(memberId);
        Payment payment = Payment.forSubscription(member, plan, createOrderNo(SUBSCRIPTION_ORDER_PREFIX));
        paymentRepository.save(payment);

        return PaymentOrderResponseDto.from(payment);
    }

    @Transactional
    public PaymentOrderResponseDto createParticipationOrder(Long memberId, Long postId, String message) {
        // 신청 가능한지
        Participation participation = participationService.preparePaid(postId, memberId, message);

        // 주문 생성
        Member member = memberRepository.getReferenceById(memberId);
        Payment payment = Payment.forParticipation(
                member, participation.getId(), participation.getPost().getFee(),
                createOrderNo(PARTICIPATION_ORDER_PREFIX));
        paymentRepository.save(payment);

        return new PaymentOrderResponseDto(payment.getOrderNo(), PARTICIPATION_ORDER_NAME, payment.getAmount());
    }

    @Transactional
    public SubscriptionResponseDto confirmSubscription(Long memberId, PaymentConfirmRequestDto request) {
        Payment payment = findConfirmablePayment(memberId, request, PaymentType.SUBSCRIPTION);

        if (subscriptionService.hasActiveSubscription(memberId, payment.getPlan().getPlanType())) { // 중복 구독 방지
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 이용 중인 구독입니다.");
        }
        if (payment.getPlan().getPlanType() == PlanType.HOST) {                  // 신청 승인 상태 확인
            hostService.validatePayable(memberId);
        }

        TossConfirmResponseDto toss = requestTossConfirm(payment, request.paymentKey());

        try {
            LocalDateTime now = LocalDateTime.now();
            payment.markPaid(toss.paymentKey(), toss.method(), now);             // 결제 완료
            Subscription subscription = new Subscription(payment.getMember(), payment.getPlan(), now); // 구독 생성
            subscriptionRepository.save(subscription);
            payment.linkSubscription(subscription);                              // 결제 , 구독 연결
            if (payment.getPlan().getPlanType() == PlanType.HOST) {
                hostService.activateHost(memberId, subscription);                // 주선자 권한 부여
            }
            paymentRepository.flush();
            return SubscriptionResponseDto.from(subscription);
        } catch (RuntimeException e) {
            compensate(toss.paymentKey(), payment.getOrderNo());                 // DB 실패 -> 토스 결제 즉시 취소
            throw e;                                                             // 롤백 + 오류 응답
        }
    }

    // 결제 PAID와 신청 APPLIED를 한 트랜잭션으로 묶음
    @Transactional
    public ParticipationResponseDto confirmParticipation(Long memberId, PaymentConfirmRequestDto request) {
        Payment payment = findConfirmablePayment(memberId, request, PaymentType.PARTICIPATION); // 주문 확인
        Long participationId = payment.getParticipationId();
        participationService.validatePayable(participationId, memberId);         // 신청 확인 + 신청 행 잠금

        TossConfirmResponseDto toss = requestTossConfirm(payment, request.paymentKey()); // 토스 승인

        try {
            payment.markPaid(toss.paymentKey(), toss.method(), LocalDateTime.now()); // 결제 완료
            ParticipationResponseDto result = participationService.completePaid(participationId, memberId); //신청 완료 + 주선자 알림
            paymentRepository.flush();
            return result;
        } catch (RuntimeException e) {
            compensate(toss.paymentKey(), payment.getOrderNo());
            throw e;
        }
    }

    private void compensate(String paymentKey, String orderNo) {
        try {
            tossPaymentsClient.cancel(paymentKey, orderNo, COMPENSATION_REASON);
            log.warn("[결제-보상취소] DB 처리 실패로 결제를 취소함 orderNo={}", orderNo);
        } catch (RuntimeException ce) {
            log.error("[결제-보상취소실패] 수동 확인 필요 orderNo={}", orderNo);
        }
    }

    private Payment findConfirmablePayment(Long memberId, PaymentConfirmRequestDto request, PaymentType expectedType) {
        if (request.paymentKey() == null || request.orderId() == null || request.amount() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "결제 정보가 올바르지 않습니다.");
        }
        Payment payment = paymentRepository.findWithLockByOrderNo(request.orderId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "주문을 찾을 수 없습니다."));
        if (!payment.isOwnedBy(memberId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "본인의 주문만 결제할 수 있습니다.");
        }
        if (payment.getPaymentType() != expectedType) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "결제 종류가 올바르지 않습니다.");
        }
        if (!payment.isReady()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 처리된 주문입니다.");
        }
        if (payment.getAmount() != request.amount()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "결제 금액이 일치하지 않습니다.");
        }
        return payment;
    }

    // 토스 승인 요청
    private TossConfirmResponseDto requestTossConfirm(Payment payment, String paymentKey) {
        TossConfirmResponseDto toss = tossPaymentsClient.confirm(
                paymentKey, payment.getOrderNo(), payment.getAmount());
        if (!TOSS_STATUS_DONE.equals(toss.status()) || toss.totalAmount() != payment.getAmount()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "결제 승인 결과가 올바르지 않습니다.");
        }
        return toss;
    }

            // 주문 공통 검사

    // 내 결제내역
    public List<PaymentHistoryResponseDto> findMyPayments(Long memberId, PaymentType type) {
        List<Payment> payments = (type == null)
                ? paymentRepository.findAllByMember_IdAndStatusInOrderByCreatedAtDesc(memberId, HISTORY_STATUSES)
                : paymentRepository.findAllByMember_IdAndPaymentTypeAndStatusInOrderByCreatedAtDesc(memberId, type, HISTORY_STATUSES);

        return payments.stream()
                .map(PaymentHistoryResponseDto::from)
                .toList();
    }

    private String createOrderNo(String prefix)
    {
        return prefix + UUID.randomUUID().toString().replace("-", "");
    }
    private static final String TOSS_STATUS_DONE = "DONE";
    private static final String COMPENSATION_REASON = "서버 처리 실패로 인한 자동 취소";

    private static final Set<PaymentStatus> LIVE_STATUSES = Set.of(PaymentStatus.PAID, PaymentStatus.SETTLED);
    private static final Set<ParticipationStatus> UNDONE_STATUSES =
            Set.of(ParticipationStatus.CANCELLED, ParticipationStatus.PAYMENT_PENDING);

    public List<Long> findRefundDueIds(LocalDateTime before) {
        return paymentRepository.findRefundDueIds(
                PaymentType.PARTICIPATION, PaymentStatus.PAID, LIVE_STATUSES,
                UNDONE_STATUSES, ParticipationStatus.REJECTED,
                PostStatus.CANCELLED, PostStatus.CLOSED, before);
    }

    // 결제 한 건 전액 환불
    @Transactional
    public void refund(Long paymentId, String reason) {
        Payment payment = paymentRepository.findWithLockById(paymentId).orElse(null);
        if (payment == null || !payment.isPaid()) {
            return;
        }
        tossPaymentsClient.cancel(payment.getPgTid(), payment.getOrderNo(), reason);
        payment.markRefunded(LocalDateTime.now());
    }

    // 정산 대상을 한 번에 SETTLED로
    @Transactional
    public int settleDue(LocalDateTime before, LocalDateTime now) {
        List<Payment> due = paymentRepository.findSettlementDue(
                PaymentType.PARTICIPATION, PaymentStatus.PAID, LIVE_STATUSES,
                ParticipationStatus.ACCEPTED, PostStatus.CLOSED, before);
        due.forEach(payment -> payment.markSettled(now));
        return due.size();
    }

    // 주선자 정산 내역
    public HostSettlementResponseDto findHostSettlements(Long hostId) {
        return HostSettlementResponseDto.from(paymentRepository.findHostSettlements(
                hostId, PaymentType.PARTICIPATION,
                PaymentStatus.SETTLED, PaymentStatus.PAID,
                ParticipationStatus.ACCEPTED, LIVE_STATUSES));
    }

}
