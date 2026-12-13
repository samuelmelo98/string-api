package org.stringtecnologia.string_api.resources;

import org.springframework.boot.info.BuildProperties;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.time.Instant;

@RestController
@RequestMapping("/api/version")
public class VersionController {

    private static final Logger log =
            LoggerFactory.getLogger(VersionController.class);

    private final BuildProperties buildProperties;

    public VersionController(BuildProperties buildProperties) {
        this.buildProperties = buildProperties;
    }

    @GetMapping
    public ResponseEntity<VersionResponse> getVersion() {
        var response = new VersionResponse(
                buildProperties.getName(),
                buildProperties.get("image.version"),
                buildProperties.get("git.commit"),
                buildProperties.getTime()
        );

        log.info("VersionResponse: {}", response);

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(response);
    }

    public record VersionResponse(
            String application,
            String version,
            String commit,
            Instant buildTime
    ) {}
}

