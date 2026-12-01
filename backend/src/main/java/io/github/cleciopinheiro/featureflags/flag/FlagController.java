package io.github.cleciopinheiro.featureflags.flag;

import io.github.cleciopinheiro.featureflags.flag.FlagDtos.CreateFlagRequest;
import io.github.cleciopinheiro.featureflags.flag.FlagDtos.EnvironmentConfigResponse;
import io.github.cleciopinheiro.featureflags.flag.FlagDtos.FlagResponse;
import io.github.cleciopinheiro.featureflags.flag.FlagDtos.UpdateEnvironmentConfigRequest;
import io.github.cleciopinheiro.featureflags.flag.FlagDtos.UpdateFlagRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/flags")
@Tag(name = "Flags", description = "Manage flags and their configuration per environment")
public class FlagController {

    private final FlagService service;

    public FlagController(FlagService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "List flags")
    public List<FlagResponse> list(@RequestParam(required = false) String search,
            @RequestParam(defaultValue = "false") boolean includeArchived) {
        return service.search(search, includeArchived);
    }

    @GetMapping("/{key}")
    @Operation(summary = "Get a flag with its configuration in every environment")
    public FlagResponse get(@PathVariable String key) {
        return service.get(key);
    }

    @PostMapping
    @Operation(summary = "Create a flag (disabled in every environment)")
    public ResponseEntity<FlagResponse> create(@Valid @RequestBody CreateFlagRequest request) {
        FlagResponse created = service.create(request);
        return ResponseEntity.created(URI.create("/api/admin/flags/" + created.key())).body(created);
    }

    @PutMapping("/{key}")
    @Operation(summary = "Update name and description")
    public FlagResponse update(@PathVariable String key, @Valid @RequestBody UpdateFlagRequest request) {
        return service.update(key, request);
    }

    @PutMapping("/{key}/environments/{environmentKey}")
    @Operation(summary = "Replace the configuration of a flag in one environment",
            description = "Send the version you read; a stale version returns 409 Conflict.")
    public EnvironmentConfigResponse updateEnvironment(@PathVariable String key, @PathVariable String environmentKey,
            @Valid @RequestBody UpdateEnvironmentConfigRequest request) {
        return service.updateEnvironment(key, environmentKey, request);
    }

    @PostMapping("/{key}/archive")
    @Operation(summary = "Archive a flag", description = "Archived flags evaluate to false everywhere.")
    public FlagResponse archive(@PathVariable String key) {
        return service.setArchived(key, true);
    }

    @PostMapping("/{key}/restore")
    @Operation(summary = "Restore an archived flag")
    public FlagResponse restore(@PathVariable String key) {
        return service.setArchived(key, false);
    }
}
