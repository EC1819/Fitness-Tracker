package com.manny.fitness.oauth;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jwt.JWTParser;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

import java.text.ParseException;

// /mcp takes two kinds of token: the OAuth tokens from this server (signed with RS256) and the app's own login token
// (signed with HS256). The token's header says which one it is, and the matching decoder does the real check. A token
// that lies about its kind gains nothing: each decoder only accepts its own algorithm and its own key.
class McpTokenDecoder implements JwtDecoder {

    private final JwtDecoder oauthTokens;
    private final JwtDecoder appTokens;

    McpTokenDecoder(JwtDecoder oauthTokens, JwtDecoder appTokens) {
        this.oauthTokens = oauthTokens;
        this.appTokens = appTokens;
    }

    @Override
    public Jwt decode(String token) {
        return isRs256(token) ? oauthTokens.decode(token) : appTokens.decode(token);
    }

    private static boolean isRs256(String token) {
        try {
            return JWSAlgorithm.RS256.equals(JWTParser.parse(token).getHeader().getAlgorithm());
        } catch (ParseException e) {
            throw new BadJwtException("The token is not a JWT"); // becomes a 401
        }
    }
}
