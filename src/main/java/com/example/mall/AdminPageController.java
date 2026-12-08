package com.example.mall;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
class AdminPageController {

    @GetMapping({"/admin", "/admin/"})
    String products() {
        return "forward:/admin/products.html";
    }
}
