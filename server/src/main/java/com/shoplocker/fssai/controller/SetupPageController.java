package com.shoplocker.fssai.controller;

import com.shoplocker.fssai.service.AccountSetupService;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.view.RedirectView;

@Controller
public class SetupPageController {

    private final AccountSetupService accountSetupService;

    public SetupPageController(AccountSetupService accountSetupService) {
        this.accountSetupService = accountSetupService;
    }

    /** Browser route for the emailed/tracker setup link. Query string is preserved by forward. */
    @GetMapping("/setup")
    public String setupPage() {
        return "forward:/setup.html";
    }

    /** Tracker Download License entry point. */
    @GetMapping("/tracker-start")
    public RedirectView trackerStart(@RequestParam("license") String license) {
        AccountSetupService.TrackerStartResult result = accountSetupService.startFromTracker(license);
        String target = switch (result.state()) {
            case AccountSetupService.STATE_READY -> result.setupUrl();
            case AccountSetupService.STATE_ALREADY_SETUP -> "/setup?state=already";
            case AccountSetupService.STATE_ACCOUNT_WITH_NEW_LICENSE -> "/setup?state=new-license";
            default -> "/setup?state=not-found";
        };
        return new RedirectView(target);
    }
}
