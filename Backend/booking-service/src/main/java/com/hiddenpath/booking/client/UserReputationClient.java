package com.hiddenpath.booking.client;

import com.hiddenpath.booking.client.dto.UserMeResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;

@FeignClient(name = "USER-REPUTATION-SERVICE")
public interface UserReputationClient {

    @GetMapping("/api/users/me")
    UserMeResponse getMe();
}
