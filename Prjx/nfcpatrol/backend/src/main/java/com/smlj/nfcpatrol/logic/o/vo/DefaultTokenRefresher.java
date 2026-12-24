package com.smlj.nfcpatrol.logic.o.vo;

import com.smlj.nfcpatrol.core.TokenRefresher;
import com.smlj.nfcpatrol.core.o.dto.TokenPair;
import org.springframework.stereotype.Component;

@Component
public class DefaultTokenRefresher implements TokenRefresher {
    @Override
    public TokenPair refresh() {
        return null;
    }
}
