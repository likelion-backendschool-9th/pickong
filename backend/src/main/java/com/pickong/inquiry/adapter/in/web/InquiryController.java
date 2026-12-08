package com.pickong.inquiry.adapter.in.web;

import com.pickong.common.security.CurrentUser;
import com.pickong.common.security.LoginUser;
import com.pickong.inquiry.adapter.in.web.request.CreateInquiryRequest;
import com.pickong.inquiry.application.dto.InquiryPage;
import com.pickong.inquiry.application.dto.InquiryView;
import com.pickong.inquiry.application.port.in.InquiryUseCase;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class InquiryController {

    private final InquiryUseCase inquiries;

    public InquiryController(InquiryUseCase inquiries) {
        this.inquiries = inquiries;
    }

    @PostMapping("/inquiries")
    @ResponseStatus(HttpStatus.CREATED)
    public InquiryView create(@CurrentUser LoginUser user, @RequestBody @Valid CreateInquiryRequest request) {
        return inquiries.create(user.userId(), request.type(), request.content());
    }

    @GetMapping("/inquiries")
    public InquiryPage list(@CurrentUser LoginUser user, @RequestParam(defaultValue = "0") int page) {
        return inquiries.list(user.userId(), page);
    }

    @GetMapping("/inquiries/{inquiryId}")
    public InquiryView detail(@CurrentUser LoginUser user, @PathVariable UUID inquiryId) {
        return inquiries.detail(user.userId(), inquiryId);
    }

    @DeleteMapping("/inquiries/{inquiryId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancel(@CurrentUser LoginUser user, @PathVariable UUID inquiryId) {
        inquiries.cancel(user.userId(), inquiryId);
    }
}
