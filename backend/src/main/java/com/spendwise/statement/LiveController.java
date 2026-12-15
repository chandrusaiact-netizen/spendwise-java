package com.spendwise.statement;

import com.spendwise.common.ApiException;
import com.spendwise.common.ApiResponse;
import com.spendwise.security.AuthUser;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/api/live")
@RequiredArgsConstructor
class LiveController {
    private static final int MAX_BYTES = 16_384;
    private final LiveService live;

    record Link(String path) {
    }

    @GetMapping
    ApiResponse<LiveService.Status> status(@AuthenticationPrincipal AuthUser me) {
        return ApiResponse.ok(live.status(me.id()));
    }

    @PostMapping("/link")
    @ResponseStatus(HttpStatus.CREATED)
    ApiResponse<Link> connect(@AuthenticationPrincipal AuthUser me) {
        return ApiResponse.ok(new Link("/api/live/in/" + live.connect(me.id())), "Link created");
    }

    @DeleteMapping("/link")
    ApiResponse<LiveService.Status> disconnect(@AuthenticationPrincipal AuthUser me) {
        live.disconnect(me.id());
        return ApiResponse.ok(live.status(me.id()), "Live updates turned off");
    }

    /** Called by the phone. The body is read by hand because Shortcuts may send any content type. */
    @PostMapping("/in/{token}")
    ApiResponse<LiveService.Received> receive(@PathVariable String token, HttpServletRequest req) throws IOException {
        byte[] body = req.getInputStream().readNBytes(MAX_BYTES + 1);
        if (body.length > MAX_BYTES) throw ApiException.badRequest("The message is too long", "text");
        return ApiResponse.ok(live.receive(token, new String(body, StandardCharsets.UTF_8)));
    }
}
