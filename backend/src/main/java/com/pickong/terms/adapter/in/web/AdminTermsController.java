package com.pickong.terms.adapter.in.web;

import com.pickong.terms.application.dto.TermsOverview;
import com.pickong.terms.application.port.in.AdminTermsQueryUseCase;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AdminTermsController {

    private final AdminTermsQueryUseCase terms;

    public AdminTermsController(AdminTermsQueryUseCase terms) {
        this.terms = terms;
    }

    @GetMapping("/admin/terms")
    public TermsOverview overview() {
        return terms.overview();
    }
}
