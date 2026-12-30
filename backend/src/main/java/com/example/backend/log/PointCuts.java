package com.example.backend.log;

import org.aspectj.lang.annotation.Pointcut;

public class PointCuts {

    @Pointcut("@annotation(org.springframework.web.bind.annotation.ExceptionHandler)")
    public void allException() {
    }

    @Pointcut("execution(* com.example.backend.service.PaymentService.createSubscriptionOrder(..))")
    public void createSubscriptionOrder() {
    }

    @Pointcut("execution(* com.example.backend.service.PaymentService.confirmSubscription(..))")
    public void confirmSubscription() {
    }

    @Pointcut("execution(* com.example.backend.service.AuthService.signup(..))")
    public void signup() {
    }

    @Pointcut("execution(* com.example.backend.service.AuthService.login(..))")
    public void login() {
    }

    @Pointcut("execution(* com.example.backend.service.MemberService.update(..))")
    public void updateMember() {
    }

    @Pointcut("execution(* com.example.backend.service.MemberService.delete(..))")
    public void deleteMember() {
    }

    @Pointcut("execution(* com.example.backend.service.PostService.createPost(..))")
    public void createPost() {
    }

    @Pointcut("execution(* com.example.backend.service.PostService.deletePost(..))"
            + " || execution(* com.example.backend.service.PostService.closePost(..))"
            + " || execution(* com.example.backend.service.PostService.reopenPost(..))"
            + " || execution(* com.example.backend.service.PostService.cancelPost(..))")
    public void changePostState() {
    }

    @Pointcut("execution(* com.example.backend.service.ParticipationServiceImpl.apply(..))"
            + " || execution(* com.example.backend.service.ParticipationServiceImpl.accept(..))"
            + " || execution(* com.example.backend.service.ParticipationServiceImpl.reject(..))"
            + " || execution(* com.example.backend.service.ParticipationServiceImpl.cancel(..))")
    public void changeParticipation() {
    }

    @Pointcut("execution(* com.example.backend.service.ChatRoomService.create(..))")
    public void createChatRoom() {
    }

    @Pointcut("execution(* com.example.backend.service.ReportService.save(..))")
    public void saveReport() {
    }

    @Pointcut("execution(* com.example.backend.service.ReportService.updateStatus(..))")
    public void updateReportStatus() {
    }

    @Pointcut("execution(* com.example.backend.service.BlockService.block(..))"
            + " || execution(* com.example.backend.service.BlockService.unblock(..))")
    public void changeBlock() {
    }
}
