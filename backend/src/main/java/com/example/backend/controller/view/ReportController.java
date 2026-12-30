package com.example.backend.controller.view;


import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

@Controller
@RequestMapping("/report")
public class ReportController {

    // 신고 접수 페이지 이동
    @GetMapping
    public String reportPage() {
        return "report";
    }
}
