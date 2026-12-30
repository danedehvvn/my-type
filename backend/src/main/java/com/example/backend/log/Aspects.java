package com.example.backend.log;

import com.example.backend.model.dto.ReportDto;
import com.example.backend.model.dto.SubscriptionResponseDto;
import com.example.backend.model.dto.chat.ChatRoomDto;
import com.example.backend.model.dto.member.MemberSignupDto;
import com.example.backend.model.dto.participation.ParticipationResponseDto;
import com.example.backend.model.dto.payment.PaymentConfirmRequestDto;
import com.example.backend.model.dto.payment.PaymentOrderResponseDto;
import com.example.backend.security.TokenResult;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.AfterReturning;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.server.ResponseStatusException;

@Slf4j
@Aspect
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 2)
public class Aspects {

    // 예외 핸들러 실행 결과의 상태 코드를 기준으로 예외 로그를 남긴다.
    @Around("com.example.backend.log.PointCuts.allException()")
    public Object allExceptionLog(ProceedingJoinPoint joinPoint) throws Throwable {
        Object result = joinPoint.proceed();
        Throwable ex = findException(joinPoint.getArgs());

        int status = (result instanceof ResponseEntity<?> re) ? re.getStatusCode().value() : 500;
        HttpServletRequest request = currentRequest();
        String method = request != null ? request.getMethod() : "-";
        String uri = request != null ? request.getRequestURI() : "-";

        String message = (ex != null) ? reasonOf(ex) : "-";
        if (status >= 500) {
            log.error("[{}] {} {} - {}", status, method, uri, message, ex);
        } else {
            log.warn("[{}] {} {} - {}", status, method, uri, message);
        }

        return result;
    }

    // 구독 주문 생성의 성공/실패를 memberId, orderNo와 함께 기록한다.
    @Around("com.example.backend.log.PointCuts.createSubscriptionOrder()")
    public Object createSubscriptionOrderLog(ProceedingJoinPoint joinPoint) throws Throwable {
        Object[] args = joinPoint.getArgs();
        try {
            Object result = joinPoint.proceed();
            if (result instanceof PaymentOrderResponseDto dto) {
                log.info("[결제-주문생성] memberId={} planId={} orderNo={} amount={}",
                        args[0], args[1], dto.orderNo(), dto.amount());
            }
            return result;
        } catch (Throwable e) {
            log.warn("[결제-주문생성 실패] memberId={} planId={} reason={}", args[0], args[1], reasonOf(e));
            throw e;
        }
    }

    // 결제 승인(+구독 생성)의 성공/실패를 orderId, 금액, 사유와 함께 기록한다.
    @Around("com.example.backend.log.PointCuts.confirmSubscription()")
    public Object confirmSubscriptionLog(ProceedingJoinPoint joinPoint) throws Throwable {
        Object[] args = joinPoint.getArgs();
        PaymentConfirmRequestDto req = args[1] instanceof PaymentConfirmRequestDto r ? r : null;
        try {
            Object result = joinPoint.proceed();
            if (result instanceof SubscriptionResponseDto dto) {
                log.info("[결제-승인완료] memberId={} orderId={} amount={} subscriptionId={} planType={}",
                        args[0], req != null ? req.orderId() : "-", req != null ? req.amount() : "-",
                        dto.subscriptionId(), dto.planType());
            }
            return result;
        } catch (Throwable e) {
            log.warn("[결제-승인실패] memberId={} orderId={} amount={} reason={}",
                    args[0], req != null ? req.orderId() : "-", req != null ? req.amount() : "-", reasonOf(e));
            throw e;
        }
    }

    @AfterReturning("com.example.backend.log.PointCuts.signup()")
    public void signupLog(JoinPoint joinPoint) {
        if (joinPoint.getArgs()[0] instanceof MemberSignupDto dto) {
            log.info("[회원-가입] nickname={}", dto.getNickname());
        }
    }

    @AfterReturning(pointcut = "com.example.backend.log.PointCuts.login()", returning = "result")
    public void loginLog(TokenResult result) {
        log.info("[회원-로그인] memberId={}", result.user() != null ? result.user().id() : "-");
    }

    @AfterReturning("com.example.backend.log.PointCuts.updateMember()")
    public void updateMemberLog(JoinPoint joinPoint) {
        log.info("[회원-수정] memberId={}", joinPoint.getArgs()[1]);
    }

    @AfterReturning("com.example.backend.log.PointCuts.deleteMember()")
    public void deleteMemberLog(JoinPoint joinPoint) {
        log.info("[회원-탈퇴] memberId={}", joinPoint.getArgs()[1]);
    }

    @AfterReturning(pointcut = "com.example.backend.log.PointCuts.createPost()", returning = "postId")
    public void createPostLog(JoinPoint joinPoint, Long postId) {
        log.info("[게시글-작성] memberId={} postId={}", joinPoint.getArgs()[0], postId);
    }

    @AfterReturning("com.example.backend.log.PointCuts.changePostState()")
    public void changePostStateLog(JoinPoint joinPoint) {
        Object[] args = joinPoint.getArgs();
        log.info("[게시글-{}] postId={} memberId={}", joinPoint.getSignature().getName(), args[0], args[1]);
    }

    @AfterReturning(pointcut = "com.example.backend.log.PointCuts.changeParticipation()", returning = "dto")
    public void changeParticipationLog(JoinPoint joinPoint, ParticipationResponseDto dto) {
        log.info("[참여-{}] postId={} participationId={} memberId={} status={}",
                joinPoint.getSignature().getName(), dto.postId(), dto.id(), dto.memberId(), dto.status());
    }

    @AfterReturning(pointcut = "com.example.backend.log.PointCuts.createChatRoom()", returning = "dto")
    public void createChatRoomLog(JoinPoint joinPoint, ChatRoomDto dto) {
        log.info("[채팅-방생성] postId={} roomId={}", joinPoint.getArgs()[0], dto.id());
    }

    @AfterReturning("com.example.backend.log.PointCuts.saveReport()")
    public void saveReportLog(JoinPoint joinPoint) {
        Object[] args = joinPoint.getArgs();
        if (args[0] instanceof ReportDto dto) {
            log.info("[신고-접수] reporterId={} targetType={} targetId={}", args[1], dto.targetType(), dto.targetId());
        }
    }

    @AfterReturning("com.example.backend.log.PointCuts.updateReportStatus()")
    public void updateReportStatusLog(JoinPoint joinPoint) {
        Object[] args = joinPoint.getArgs();
        log.info("[신고-처리] reportId={} adminId={} status={}", args[0], args[1], args[2]);
    }

    // 예외 처리 메서드의 인자들 중 예외 객체를 찾아 반환한다.
    private Throwable findException(Object[] args) {
        for (Object arg : args) {
            if (arg instanceof Throwable t) return t;
        }
        return null;
    }

    // 현재 HTTP 요청을 반환한다. 웹 요청 밖이면 null.
    private HttpServletRequest currentRequest() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            return attrs.getRequest();
        }
        return null;
    }

    // 예외에서 로그용 사유를 꺼낸다. ResponseStatusException이면 reason, 아니면 message.
    private String reasonOf(Throwable e) {
        if (e instanceof ResponseStatusException rse) {
            return rse.getReason();
        }
        return e.getMessage();
    }
}
