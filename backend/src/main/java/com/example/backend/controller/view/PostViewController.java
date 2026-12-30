package com.example.backend.controller.view;

import com.example.backend.model.dto.participation.ApplicantProfileDto;
import com.example.backend.service.ParticipationService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;

import java.util.List;

@Controller
@RequestMapping("/posts")
public class PostViewController {

    private final ParticipationService participationService;
    private final String tossClientKey;

    @Autowired
    public PostViewController(ParticipationService participationService,
                              @Value("${toss.payments.client-key:}") String tossClientKey) {
        this.participationService = participationService;
        this.tossClientKey = tossClientKey;
    }

    @GetMapping
    public String create(@AuthenticationPrincipal Long memberId) {
        if(memberId == null) return "redirect:/login?redirect=/posts";
        return "post-form";
    }

    @GetMapping("/{postId}")
    public String detail(@PathVariable Long postId,
                         @AuthenticationPrincipal Long memberId,
                         Model model) {
        model.addAttribute("postId", postId);
        model.addAttribute("loggedIn", memberId != null);
        model.addAttribute("myId", memberId);
        model.addAttribute("tossClientKey", tossClientKey);
        return "post-detail";
    }

    @GetMapping("/{postId}/edit")
    public String edit(@PathVariable Long postId,
                       Model model) {
        model.addAttribute("postId", postId);
        return "post-form";
    }

    @GetMapping("/{postId}/rating")
    public String rating(@PathVariable Long postId, Model model) {
        model.addAttribute("postId", postId);
        return "host-rating";
    }

    @GetMapping("/{postId}/applicants")
    public String applicants(@PathVariable Long postId,
                             @AuthenticationPrincipal Long memberId,
                             Model model) {

        List<ApplicantProfileDto> applicantProfiles = participationService.findApplicantProfiles(postId, memberId);

        model.addAttribute("postId", postId);
        model.addAttribute("applicantProfiles", applicantProfiles);
        return "applicants";
    }
}