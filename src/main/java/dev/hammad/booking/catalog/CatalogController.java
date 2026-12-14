package dev.hammad.booking.catalog;

import dev.hammad.booking.common.ApiException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
@Tag(name = "Catalog", description = "Services and providers")
public class CatalogController {

    private final OfferingRepository offerings;
    private final ProviderRepository providers;

    public CatalogController(OfferingRepository offerings, ProviderRepository providers) {
        this.offerings = offerings;
        this.providers = providers;
    }

    @GetMapping("/services")
    @Operation(summary = "List active services")
    public List<CatalogDtos.ServiceResponse> services() {
        return offerings.findByActiveTrueOrderByName().stream().map(CatalogDtos.ServiceResponse::of).toList();
    }

    @PostMapping("/services")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Create a service (admin)")
    public CatalogDtos.ServiceResponse createService(@Valid @RequestBody CatalogDtos.CreateServiceRequest req) {
        if (offerings.existsByNameIgnoreCase(req.name())) {
            throw ApiException.conflict("A service with this name already exists");
        }
        return CatalogDtos.ServiceResponse.of(
                offerings.save(new Offering(req.name(), req.durationMinutes(), req.priceCents())));
    }

    @GetMapping("/providers")
    @Operation(summary = "List active providers")
    public List<CatalogDtos.ProviderResponse> providers() {
        return providers.findByActiveTrueOrderByName().stream().map(CatalogDtos.ProviderResponse::of).toList();
    }

    @PostMapping("/providers")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Create a provider (admin)")
    public CatalogDtos.ProviderResponse createProvider(@Valid @RequestBody CatalogDtos.CreateProviderRequest req) {
        if (!req.workEnd().isAfter(req.workStart())) {
            throw ApiException.badRequest("workEnd must be after workStart");
        }
        return CatalogDtos.ProviderResponse.of(
                providers.save(new Provider(req.name(), req.title(), req.workStart(), req.workEnd())));
    }
}
