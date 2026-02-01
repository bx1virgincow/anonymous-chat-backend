package com.chat.anonymous_chat.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;

@Service
@Slf4j
public class ShareCodeService {
    private static final String CHARACTERS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int CODE_LENGTH = 5;
    private static final int MAX_ATTEMPTS = 100;

    // In-memory set of used codes (in production, use Redis or DB)
    private final Set<String> usedCodes = new HashSet<>();

    // generate a unique share code
    public synchronized String generateShareCode(){
        Random random = new Random();
        String code;
        int attempts = 0;

        do {
            if (attempts > MAX_ATTEMPTS){
               throw new IllegalStateException("Unable to generate unique share code after " + MAX_ATTEMPTS + " attempts");
            }

            StringBuilder stringBuilder = new StringBuilder();
            for (int i = 0; i < CODE_LENGTH; i++){
                stringBuilder.append(CHARACTERS.charAt(random.nextInt(CHARACTERS.length())));
            }
            code = stringBuilder.toString();
            attempts++;
        } while (usedCodes.contains(code));

        usedCodes.add(code);
        log.debug("Generated new share code: {}", code);
        return code;
    }


    // validate share code
    public boolean isValidShareCode(String code){
        if(code == null || code.length() != CODE_LENGTH){
            return false;
        }

        for(char c: code.toCharArray()){
            if(CHARACTERS.indexOf(c) == -1){
                return false;
            }
        }

        return true;
    }

    // parse shareable code
    public ShareCodeParts parseShareable(String shareable){
        if(shareable == null || !shareable.contains("#")){
            return null;
        }

        String[] parts = shareable.split("#");
        if(parts.length != 2){
            return null;
        }

        return new ShareCodeParts(parts[0], parts[1]);
    }

    // helper record for parse share codes
    public record  ShareCodeParts(String displayName, String shareCode){}
}
