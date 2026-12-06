package com.pickong.creator.adapter.in.web;

import com.pickong.common.security.CurrentUser;
import com.pickong.common.security.LoginUser;
import com.pickong.creator.application.port.in.CreatorUseCase;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class CreatorController {

    private final CreatorUseCase creators;

    public CreatorController(CreatorUseCase creators) {
        this.creators = creators;
    }

    @PostMapping(value = "/creators/apply", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public CreatorApplicationResponse apply(@CurrentUser LoginUser user, @RequestBody String body) {
        return CreatorApplicationResponse.from(creators.apply(user.userId(), ApplyCreatorRequest.parse(body).toCommand()));
    }

    @GetMapping("/me/creator")
    public MyCreatorResponse myStatus(@CurrentUser LoginUser user) {
        return MyCreatorResponse.from(creators.myStatus(user.userId()));
    }
}
