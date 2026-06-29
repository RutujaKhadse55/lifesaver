package com.lifesaver.repository;

import com.lifesaver.model.GoogleOAuthToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface GoogleOAuthTokenRepository extends JpaRepository<GoogleOAuthToken, String> {
}
