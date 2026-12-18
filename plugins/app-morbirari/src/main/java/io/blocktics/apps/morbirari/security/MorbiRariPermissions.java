package io.blocktics.apps.morbirari.security;

import io.blocktics.platform.security.PermissionContribution;
import io.blocktics.platform.security.PermissionDefinition;
import org.springframework.stereotype.Component;

import java.util.List;

import static io.blocktics.platform.security.PermissionDefinition.instance;

@Component
public class MorbiRariPermissions implements PermissionContribution {

    private static final String GROUP = "Morbi Rari";

    @Override
    public List<PermissionDefinition> permissions() {
        return List.of(
                instance("morbirari:monitor:read", GROUP, "Consultar estado del catálogo, Meilisearch e historial de ingestas ETL", null),
                instance("morbirari:config:manage", GROUP, "Configurar parámetros de consulta y búsqueda de Morbi Rari", null)
        );
    }
}
