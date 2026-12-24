package com.greenviya.ai;

import com.greenviya.common.AdminOnly;
import com.greenviya.common.ApiException;
import com.greenviya.common.Audit;
import com.greenviya.common.Current;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/library")
public class LibraryController {
    private final Library library;
    private final Audit audit;

    public LibraryController(Library library, Audit audit) {
        this.library = library;
        this.audit = audit;
    }

    @AdminOnly("CONTENT")
    @GetMapping
    Map<String, Boolean> status() { return Map.of("semantic", library.semantic()); }

    @AdminOnly("CONTENT")
    @PostMapping("/index")
    Map<String, Integer> index(@AuthenticationPrincipal Jwt jwt) {
        if (!library.semantic()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Search by meaning needs pgvector and AI_EMBEDDING_MODEL");
        }
        int entries = library.index();
        audit.log(Current.id(jwt), "LIBRARY_INDEXED", String.valueOf(entries));
        return Map.of("entries", entries);
    }
}
