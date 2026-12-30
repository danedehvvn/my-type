package com.example.backend.controller.view;


import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;

@Controller
@RequestMapping("/admin")
public class AdminController {

    @GetMapping()
    public String adminPage() {
        return "admin";
    }

    @GetMapping("/members")
    public String getMembers() {
        return "admin/members";
    }

    @GetMapping("/members/{id}")
    public String memberDetailPage(@PathVariable(name = "id") Long id, Model model) {
        model.addAttribute("id", id);
        return "admin/member-detail";
    }

    @GetMapping("/reports")
    public String reportPage() {
        return "admin/reports";
    }

    @GetMapping("/reports/{id}")
    public String reportDetailPage(@PathVariable(name = "id") Long id, Model model) {
        model.addAttribute("id", id);
        return "reports-detail";
    }

    @GetMapping("/restrictions")
    public String restrictionPage() {
        return "admin/restrictions";
    }

    @GetMapping("/hosts")
    public String hostPage() {
        return "admin/hosts";
    }

    @GetMapping("/photos")
    public String photoPage() {
        return "admin/photos";
    }

    @GetMapping("/post-cancellations")
    public String postCancellationPage() {return "admin/post-cancellations";}
}
