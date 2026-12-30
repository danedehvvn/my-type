package com.example.backend.model.repository;

import com.example.backend.model.dto.payment.HostSettlementItemDto;
import com.example.backend.model.entity.Payment;
import com.example.backend.model.enums.ParticipationStatus;
import com.example.backend.model.enums.PaymentStatus;
import com.example.backend.model.enums.PaymentType;
import com.example.backend.model.enums.PostStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    Optional<Payment> findByOrderNo(String orderNo);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Payment> findWithLockByOrderNo(String orderNo);

    // 내 결제내역
    @EntityGraph(attributePaths = "plan")
    List<Payment> findAllByMember_IdAndStatusInOrderByCreatedAtDesc(
            Long memberId, Collection<PaymentStatus> statuses);

    // 내 결제 내역중 구독/참가비 구분
    @EntityGraph(attributePaths = "plan")
    List<Payment> findAllByMember_IdAndPaymentTypeAndStatusInOrderByCreatedAtDesc(
            Long memberId, PaymentType paymentType, Collection<PaymentStatus> statuses);


    // 결제 대기 또는 결제 완료 내역 존재 여부 확인
    boolean existsByParticipationIdInAndStatusIn(Collection<Long> participationIds,
            Collection<PaymentStatus> statuses);

    // 중복 환불 방지
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Payment> findWithLockById(Long id);

    // 결제 번호 확인
    @Query("""
            SELECT pay.id FROM Payment pay, Participation pa
            WHERE pa.id = pay.participationId
              AND pay.paymentType = :type
              AND pay.status = :paid
              AND (
                    EXISTS (SELECT 1 FROM Payment newer
                            WHERE newer.participationId = pay.participationId
                              AND newer.id > pay.id
                              AND newer.status IN :paidStatuses)
                 OR (pa.status IN :undone AND pa.updatedAt < :before)
                 OR (pa.status = :rejected AND pa.decidedAt < :before
                     AND (pa.post.status = :postCancelled
                          OR (pa.post.status = :postClosed AND pa.post.closedAt < :before)))
              )
            """)
    List<Long> findRefundDueIds(@Param("type") PaymentType type,
                                @Param("paid") PaymentStatus paid,
                                @Param("paidStatuses") Collection<PaymentStatus> paidStatuses,
                                @Param("undone") Collection<ParticipationStatus> undone,
                                @Param("rejected") ParticipationStatus rejected,
                                @Param("postCancelled") PostStatus postCancelled,
                                @Param("postClosed") PostStatus postClosed,
                                @Param("before") LocalDateTime before);

    // 정산 대상 결제
    @Query("""
            SELECT pay FROM Payment pay, Participation pa
            WHERE pa.id = pay.participationId
              AND pay.paymentType = :type
              AND pay.status = :paid
              AND pa.status = :accepted
              AND pa.post.status = :postClosed
              AND pa.post.meetAt < :before
              AND NOT EXISTS (SELECT 1 FROM Payment newer
                              WHERE newer.participationId = pay.participationId
                                AND newer.id > pay.id
                                AND newer.status IN :paidStatuses)
            """)
    List<Payment> findSettlementDue(@Param("type") PaymentType type,
                                    @Param("paid") PaymentStatus paid,
                                    @Param("paidStatuses") Collection<PaymentStatus> paidStatuses,
                                    @Param("accepted") ParticipationStatus accepted,
                                    @Param("postClosed") PostStatus postClosed,
                                    @Param("before") LocalDateTime before);

    // 주선자 정산 내역
    @Query("""
            SELECT new com.example.backend.model.dto.payment.HostSettlementItemDto(
                       pay.id, po.id, po.title, pay.amount, pay.status, pay.paidAt, pay.settledAt)
            FROM Payment pay, Participation pa JOIN pa.post po
            WHERE pa.id = pay.participationId
              AND pay.paymentType = :type
              AND po.member.id = :hostId
              AND (pay.status = :settled OR (pay.status = :paid AND pa.status = :accepted))
              AND NOT EXISTS (SELECT 1 FROM Payment newer
                              WHERE newer.participationId = pay.participationId
                                AND newer.id > pay.id
                                AND newer.status IN :liveStatuses)
            ORDER BY pay.paidAt DESC
            """)
    List<HostSettlementItemDto> findHostSettlements(@Param("hostId") Long hostId,
                                                    @Param("type") PaymentType type,
                                                    @Param("settled") PaymentStatus settled,
                                                    @Param("paid") PaymentStatus paid,
                                                    @Param("accepted") ParticipationStatus accepted,
                                                    @Param("liveStatuses") Collection<PaymentStatus> liveStatuses);

}
