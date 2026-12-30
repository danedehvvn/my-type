package com.example.backend.controller.view;

import com.example.backend.service.ChatRoomService;
import com.example.backend.service.MemberService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDate;
import java.time.Period;


@Controller
public class PageController {

    private final MemberService memberService;
    private final ChatRoomService chatRoomService;

    public PageController(MemberService memberService, ChatRoomService chatRoomService) {
        this.memberService = memberService;
        this.chatRoomService = chatRoomService;
    }

    @GetMapping("/chats")
    public String chats(@AuthenticationPrincipal Long memberId,
                        @RequestParam(required = false) Long room,
                        Model model) {
        model.addAttribute("rooms", chatRoomService.findAllSummaryByMemberId(memberId));
        model.addAttribute("myId", memberId);
        model.addAttribute("initialRoom", room);
        return "chats";
    }

    @GetMapping("/profiles/{memberId}")
    public String profile(@PathVariable Long memberId, @AuthenticationPrincipal Long myId, Model model) {
        if (memberId.equals(myId)) return "redirect:/mypage";
        model.addAttribute("memberId", memberId);
        LocalDate birthDate = memberService.getMemberById(memberId).birthDate();
        model.addAttribute("age", Period.between(birthDate, LocalDate.now()).getYears());
        return "profile";
    }

    @GetMapping("/")
    public String home(@AuthenticationPrincipal Long memberId, Model model) {
        model.addAttribute("loggedIn", memberId != null);
        return "index";
    }
}
