package com.yourconsultancy.template.saas.web;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Renders the public-facing landing page using Thymeleaf.
 *
 * <p>This is here because most SaaS apps need a marketing surface, and
 * folding it into the same deployable saves an extra service. For more
 * elaborate marketing sites, use {@code marketing-site-starter} instead
 * and only let this template handle the authenticated app.
 */
@Controller
public class LandingController {

    @Value("${spring.application.name}")
    private String appName;

    @Value("${app.client-id}")
    private String clientId;

    @GetMapping("/")
    public String index(Model model) {
        model.addAttribute("appName", appName);
        model.addAttribute("clientId", clientId);
        return "index";
    }
}
