
package com.umc.movie.repository;

import com.umc.movie.entity.Rating;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RatingRepository extends JpaRepository<Rating, Long> {

    // 5주차: 회원별 평점 목록 조회
    List<Rating> findByMember_MemberIdOrderByRatingIdDesc(Long memberId);

    // 6주차: 같은 영화에 대한 평점 중복 확인
    boolean existsByMember_MemberIdAndMovieId(Long memberId, Long movieId);
}
