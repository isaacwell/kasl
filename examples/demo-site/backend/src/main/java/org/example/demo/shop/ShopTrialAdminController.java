package org.example.demo.shop;

import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.security.RequiresPermission;
import jakarta.validation.Valid;
import org.example.demo.shop.ShopDtos.ShopOrderTrial;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** 다음 주문 한 건의 실패나 거부를 예약하는 관리자 API. */
@RestController
@Profile(ShopFeature.SELLING)
public class ShopTrialAdminController {

    /** 관리자 API의 주소. */
    public static final String BASE = "/api/admin/shop-trial";

    private final ShopOrderTrials trials;

    ShopTrialAdminController(ShopOrderTrials trials) {
        this.trials = trials;
    }

    @GetMapping(BASE)
    @RequiresPermission(menu = ShopFeature.TRIAL_MENU, action = PermissionAction.VIEW)
    ShopOrderTrial get() {
        return trials.current();
    }

    @PutMapping(BASE)
    @RequiresPermission(menu = ShopFeature.TRIAL_MENU, action = PermissionAction.UPDATE)
    ShopOrderTrial update(@Valid @RequestBody ShopOrderTrial trial) {
        return trials.update(trial);
    }
}
