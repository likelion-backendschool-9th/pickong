package com.pickong.notification.adapter.in.web;

import com.pickong.common.security.CurrentUser;
import com.pickong.common.security.LoginUser;
import com.pickong.notification.adapter.in.web.request.RegisterDeviceRequest;
import com.pickong.notification.adapter.in.web.request.UpdateDeviceRequest;
import com.pickong.notification.adapter.in.web.response.DeviceResponse;
import com.pickong.notification.application.port.in.DeviceUseCase;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** 푸시를 받는 내 기기 (#383, common 5.20). 모두 로그인이 필요하고 내 기기만 다룹니다. */
@RestController
public class DeviceController {

    private final DeviceUseCase devices;

    public DeviceController(DeviceUseCase devices) {
        this.devices = devices;
    }

    /** GET /api/v1/me/devices — 내 기기, 마지막 사용 최근 순 */
    @GetMapping("/me/devices")
    public List<DeviceResponse> list(@CurrentUser LoginUser me) {
        return devices.list(me.userId()).stream().map(DeviceResponse::from).toList();
    }

    /** POST /api/v1/me/devices — FCM 토큰 등록 · 갱신 (토큰 기준 한 행, 200) */
    @PostMapping("/me/devices")
    public DeviceResponse register(@CurrentUser LoginUser me, @RequestBody RegisterDeviceRequest request) {
        return DeviceResponse.from(devices.register(me.userId(), request.token(), request.platform(), request.name()));
    }

    /** PATCH /api/v1/me/devices/{deviceId} — 기기별 푸시 켬/끔. 내 기기가 아니면 404 */
    @PatchMapping("/me/devices/{deviceId}")
    public DeviceResponse update(@CurrentUser LoginUser me, @PathVariable long deviceId,
                                 @RequestBody UpdateDeviceRequest request) {
        return DeviceResponse.from(devices.updatePushEnabled(me.userId(), deviceId, request.toPushEnabled()));
    }

    /** DELETE /api/v1/me/devices/{deviceId} — 등록 해제 (204). 내 기기가 아니면 404 */
    @DeleteMapping("/me/devices/{deviceId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@CurrentUser LoginUser me, @PathVariable long deviceId) {
        devices.remove(me.userId(), deviceId);
    }
}
