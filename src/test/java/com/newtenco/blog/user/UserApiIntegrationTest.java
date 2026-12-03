package com.newtenco.blog.user;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class UserApiIntegrationTest {

    private static final String JOIN_JSON = """
            {"username":"love","password":"1234","email":"love@metacoding.com"}
            """;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Value("${app.jwt.secret}")
    private String jwtSecret;

    @Test
    @DisplayName("로그인은 검증 가능한 JWT를 헤더에 담고 민감정보를 본문에서 제외한다")
    void loginIssuesSignedToken() throws Exception {
        User user = userRepository.save(User.builder().username("loginuser")
                .password(passwordEncoder.encode("1234")).email("login@example.com").build());
        var result = mockMvc.perform(post("/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"loginuser\",\"password\":\"1234\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.body.id").value(user.getId()))
                .andExpect(jsonPath("$.body.password").doesNotExist())
                .andExpect(jsonPath("$.body.accessToken").doesNotExist())
                .andReturn();
        String authorization = result.getResponse().getHeader("Authorization");
        assertThat(authorization).startsWith("Bearer ");
        var token = JWT.require(Algorithm.HMAC512(jwtSecret)).build()
                .verify(authorization.substring("Bearer ".length()));
        assertThat(token.getSubject()).isEqualTo("loginuser");
        assertThat(token.getClaim("id").asInt()).isEqualTo(user.getId());
        assertThat(token.getClaim("password").isMissing()).isTrue();
        assertThat(token.getClaim("email").isMissing()).isTrue();
        assertThat(token.getExpiresAtAsInstant().getEpochSecond()
                - token.getIssuedAtAsInstant().getEpochSecond()).isEqualTo(1800);
    }

    @Test
    @DisplayName("잘못된 비밀번호와 없는 회원은 같은 로그인 실패 응답을 반환한다")
    void loginRejectsInvalidCredentials() throws Exception {
        userRepository.save(User.builder().username("loginuser")
                .password(passwordEncoder.encode("1234")).email("login@example.com").build());
        for (String username : new String[]{"loginuser", "missinguser"}) {
            var response = mockMvc.perform(post("/login").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"username\":\"" + username + "\",\"password\":\"wrong\"}"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.body.code").value("LOGIN_FAILED"))
                    .andReturn().getResponse();
            assertThat(response.getHeader("Authorization")).isNull();
        }
    }

    @Test
    @DisplayName("빈 로그인 정보는 필드 오류를 포함한 400 응답을 반환한다")
    void loginValidatesInput() throws Exception {
        mockMvc.perform(post("/login").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.body.code").value("INVALID_INPUT"))
                .andExpect(jsonPath("$.body.errors.length()").value(2));
    }

    @Test
    @DisplayName("회원가입은 새 회원의 id·username·email을 돌려주고 비밀번호는 돌려주지 않는다")
    void join() throws Exception {
        mockMvc.perform(post("/join")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(JOIN_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(200))
                .andExpect(jsonPath("$.body.id").isNumber())
                .andExpect(jsonPath("$.body.username").value("love"))
                .andExpect(jsonPath("$.body.email").value("love@metacoding.com"))
                .andExpect(jsonPath("$.body.password").doesNotExist());
    }

    @Test
    @DisplayName("회원가입한 비밀번호는 BCrypt 해시로 저장되고 원래 비밀번호와 맞는다")
    void join_passwordEncoded() throws Exception {
        mockMvc.perform(post("/join")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(JOIN_JSON))
                .andExpect(status().isOk());

        User user = userRepository.findByUsername("love").orElseThrow();
        assertThat(user.getPassword()).startsWith("$2a$10$").hasSize(60);
        assertThat(passwordEncoder.matches("1234", user.getPassword())).isTrue();
    }
}
