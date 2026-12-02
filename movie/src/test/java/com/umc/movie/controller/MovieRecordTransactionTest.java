package com.umc.movie.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.umc.movie.dto.CreateMovieRecordRequest;
import com.umc.movie.entity.Favorite;
import com.umc.movie.entity.Member;
import com.umc.movie.repository.FavoriteRepository;
import com.umc.movie.repository.MemberRepository;
import com.umc.movie.repository.RatingRepository;
import com.umc.movie.util.JwtUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 선택 미션: POST /movie-records의 트랜잭션이 정말 평점까지 되돌리는지 증명합니다.
 *
 * 이 클래스에는 일부러 @Transactional을 붙이지 않았습니다.
 * 테스트 클래스에 @Transactional이 있으면 서비스의 트랜잭션이 테스트 트랜잭션에 합류해서,
 * 서비스에서 예외가 나도 롤백은 테스트가 끝날 때로 미뤄집니다.
 * 그러면 같은 트랜잭션 안에서 평점 개수를 세었을 때 저장된 평점이 그대로 보여서 "되돌렸는가"를 확인할 수 없습니다.
 * 그래서 서비스의 트랜잭션이 스스로 커밋/롤백하도록 두고, 데이터 정리는 @AfterEach에서 직접 합니다.
 */
@SpringBootTest
@AutoConfigureMockMvc
class MovieRecordTransactionTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private RatingRepository ratingRepository;

    @Autowired
    private FavoriteRepository favoriteRepository;

    @Autowired
    private JwtUtil jwtUtil;

    private Member member;
    private String authorizationHeader;

    @BeforeEach
    void setUp() {
        member = memberRepository.save(Member.builder()
                .email("recorder@umc.com")
                .password("$2a$10$abcdefghijklmnopqrstuv")
                .nickname("기록왕")
                .build());

        authorizationHeader = "Bearer " + jwtUtil.createAccessToken(member.getMemberId(), member.getEmail());
    }

    @AfterEach
    void tearDown() {
        // @Transactional이 없으므로 테스트가 남긴 데이터를 직접 지웁니다. (자식 테이블부터)
        favoriteRepository.deleteAll();
        ratingRepository.deleteAll();
        memberRepository.deleteAll();
    }

    @Test
    @DisplayName("이미 즐겨찾기한 영화에 addToFavorites true로 영화 기록을 저장하면 409 FAVORITE409_1을 응답하고 평점도 남지 않는다")
    void rollbackRatingWhenFavoriteDuplicated() throws Exception {
        // given: 550번 영화를 이미 즐겨찾기해 둔 상황
        favoriteRepository.save(Favorite.builder().member(member).movieId(550L).build());
        long ratingCountBefore = ratingRepository.count();
        long favoriteCountBefore = favoriteRepository.count();

        // when: 같은 영화에 평점 + 즐겨찾기를 한 번에 저장하면
        mockMvc.perform(post("/movie-records")
                        .header(HttpHeaders.AUTHORIZATION, authorizationHeader)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreateMovieRecordRequest(550L, 5, "인생 영화예요.", true))))
                // then 1: 즐겨찾기 중복으로 실패한다
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FAVORITE409_1"));

        // then 2: "예외가 났다"에서 멈추지 않고, 먼저 저장했던 평점까지 되돌려졌는지 확인한다
        assertThat(ratingRepository.count()).isEqualTo(ratingCountBefore);
        assertThat(ratingRepository.existsByMember_MemberIdAndMovieId(member.getMemberId(), 550L)).isFalse();
        assertThat(favoriteRepository.count()).isEqualTo(favoriteCountBefore);
    }
}
