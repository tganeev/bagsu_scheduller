package com.wol.backend.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;

class BotRateLimitFilterTest {

    @Test
    void blocksRequestsAbovePerMinuteLimitForSameIp() throws Exception {
        BotRateLimitFilter filter = new BotRateLimitFilter(2);

        assertThat(request(filter).getStatus()).isEqualTo(200);
        assertThat(request(filter).getStatus()).isEqualTo(200);

        MockHttpServletResponse blocked = request(filter);
        assertThat(blocked.getStatus()).isEqualTo(429);
        assertThat(blocked.getHeader("Retry-After")).isNotBlank();
        assertThat(blocked.getContentAsString()).contains("Слишком много запросов");
    }

    @Test
    void doesNotLimitNonBotEndpoints() throws Exception {
        BotRateLimitFilter filter = new BotRateLimitFilter(1);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/public/schedule-settings");
        request.setRemoteAddr("127.0.0.1");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, new MockFilterChain());

        assertThat(response.getStatus()).isEqualTo(200);
    }

    private MockHttpServletResponse request(BotRateLimitFilter filter) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/public/bot/groups");
        request.setRemoteAddr("127.0.0.1");
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }
}
