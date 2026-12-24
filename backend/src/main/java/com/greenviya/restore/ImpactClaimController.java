package com.greenviya.restore;

import com.greenviya.common.AdultOnly;
import com.greenviya.common.ApiException;
import com.greenviya.common.Audit;
import com.greenviya.common.Current;
import com.greenviya.photo.FileStorage;
import com.greenviya.photo.ImageSanitizer;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/**
 * Impact claims and second-person checks. A claim is self-reported until a project CHECKER who did not
 * submit it reviews it. This is not third-party certification and no carbon figures are derived.
 */
@AdultOnly
@RestController
@RequestMapping("/api/v1/projects/{projectId}/impact")
public class ImpactClaimController {
    public record Claim(UUID id, String claimType, double amount, LocalDate periodEnd, String method, boolean hasEvidence,
            String submittedBy, boolean mine, String status, String checkedByName, OffsetDateTime checkedAt,
            String checkNote) {}
    record Input(@NotNull @Pattern(regexp = "TREES_PLANTED|TREES_ALIVE|AREA_RESTORED_SQM|VOLUNTEER_HOURS|WASTE_COLLECTED_KG") String claimType,
            @Positive double amount, @NotNull @PastOrPresent LocalDate periodEnd, @NotBlank @Size(max = 1000) String method) {}
    record Review(@NotNull @Pattern(regexp = "CHECKED|DISPUTED") String status, @NotBlank @Size(max = 1000) String note) {}

    private final JdbcClient db;
    private final ProjectAccess access;
    private final FileStorage storage;
    private final Audit audit;

    public ImpactClaimController(JdbcClient db, ProjectAccess access, FileStorage storage, Audit audit) {
        this.db = db;
        this.access = access;
        this.storage = storage;
        this.audit = audit;
    }

    @GetMapping
    List<Claim> list(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID projectId) {
        access.requireReadable(Current.id(jwt), projectId);
        return db.sql("""
                select c.id, c.claim_type, c.amount, c.period_end, c.method, c.file_key is not null as has_evidence,
                  u.display_name as submitted_by, coalesce(c.submitted_by = :u, false) as mine, c.status,
                  c.checked_by_name, c.checked_at, c.check_note
                from impact_claims c left join users u on u.id = c.submitted_by
                where c.project_id = :p order by c.period_end desc, c.created_at desc""")
                .param("u", Current.id(jwt)).param("p", projectId).query(Claim.class).list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Map<String, UUID> submit(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID projectId,
            @Valid @RequestBody Input in) {
        UUID me = Current.id(jwt);
        access.requireManager(me, projectId);
        return Map.of("id", db.sql("insert into impact_claims(project_id, claim_type, amount, period_end, method, submitted_by) "
                + "values (?,?,?,?,?,?) returning id")
                .params(projectId, in.claimType(), in.amount(), in.periodEnd(), in.method().trim(), me)
                .query(UUID.class).single());
    }

    /** One photo, added by the submitter before review. It cannot be replaced afterwards. */
    @PostMapping("/{claimId}/evidence")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void evidence(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID projectId, @PathVariable UUID claimId,
            @RequestParam MultipartFile file) throws IOException {
        access.requireManager(Current.id(jwt), projectId);
        byte[] jpeg = ImageSanitizer.toCleanJpeg(file.getBytes());
        String key = UUID.randomUUID() + ".jpg";
        storage.put(key, jpeg);
        if (db.sql("update impact_claims set file_key = ? where id = ? and project_id = ? and submitted_by = ? "
                + "and file_key is null and status = 'SELF_REPORTED'")
                .params(key, claimId, projectId, Current.id(jwt)).update() == 0) {
            storage.delete(key);
            throw ApiException.bad("Evidence cannot be added to this claim");
        }
    }

    @GetMapping("/{claimId}/evidence")
    ResponseEntity<byte[]> evidence(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID projectId,
            @PathVariable UUID claimId) {
        UUID me = Current.id(jwt);
        access.requireReadable(me, projectId);
        if (!access.participant(me, projectId)) throw ApiException.forbidden();
        String key = db.sql("select file_key from impact_claims where id = ? and project_id = ? and file_key is not null")
                .params(claimId, projectId).query(String.class).optional()
                .orElseThrow(() -> ApiException.notFound("Evidence"));
        return ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG).cacheControl(CacheControl.noStore())
                .body(storage.get(key));
    }

    @PutMapping("/{claimId}/review")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void review(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID projectId, @PathVariable UUID claimId,
            @Valid @RequestBody Review in) {
        UUID me = Current.id(jwt);
        access.requireReadable(me, projectId);
        if (!"CHECKER".equals(access.role(me, projectId))) throw ApiException.forbidden();
        // A review is final, and nobody reviews their own claim.
        if (db.sql("update impact_claims set status = ?, check_note = ?, checked_at = now(), "
                + "checked_by_name = (select display_name from users where id = ?) "
                + "where id = ? and project_id = ? and status = 'SELF_REPORTED' and submitted_by is distinct from ?")
                .params(in.status(), in.note().trim(), me, claimId, projectId, me).update() == 0) {
            throw ApiException.bad("This claim cannot be reviewed by you");
        }
        audit.log(me, "IMPACT_REVIEW", claimId + " " + in.status());
    }
}
