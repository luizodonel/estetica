package com.estetica.service;

import com.estetica.model.ClinicaTenant;
import com.estetica.model.Role;
import com.estetica.model.Usuario;
import com.estetica.repository.ClinicaTenantRepository;
import com.estetica.repository.ProfissionalRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
@RequiredArgsConstructor
public class TenantResolverService {

    private final ClinicaTenantRepository tenantRepository;
    private final ProfissionalRepository profissionalRepository;
    private final com.estetica.repository.LojistaRepository lojistaRepository;
    private final jakarta.servlet.http.HttpServletRequest httpServletRequest;

    public ClinicaTenant getTenantDoUsuarioAutenticado() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getPrincipal())) {
            if (auth.getPrincipal() instanceof com.estetica.model.Lojista lojista) {
                return tenantRepository.findBySlugIgnoreCase(lojista.getSlug()).orElse(null);
            }

            if (auth.getPrincipal() instanceof Usuario usuario) {
                if (usuario.getTenant() != null) {
                    return usuario.getTenant();
                }

                if (usuario.getRole() == Role.ROLE_ADMIN) {
                    Optional<ClinicaTenant> tenantOpt = tenantRepository.findByAdminUsuarioId(usuario.getId());
                    if (tenantOpt.isPresent()) {
                        return tenantOpt.get();
                    }
                }

                if (usuario.getRole() == Role.ROLE_PROFISSIONAL) {
                    Optional<ClinicaTenant> tenantOpt = profissionalRepository.findByUsuarioId(usuario.getId())
                            .map(com.estetica.model.Profissional::getTenant);
                    if (tenantOpt.isPresent()) {
                        return tenantOpt.get();
                    }
                }
            }
        }

        // Tenta resolver pelo host/domínio da requisição HTTP pública
        String slugRequisicao = extrairSlugDaRequisicaoHttp();
        if (slugRequisicao != null && !slugRequisicao.isBlank()) {
            Optional<ClinicaTenant> tenantOpt = tenantRepository.findBySlugIgnoreCase(slugRequisicao);
            if (tenantOpt.isPresent()) {
                return tenantOpt.get();
            }
        }

        // Fallback: tenant padrão 'agendoou', 'estetica' ou primeiro tenant
        return tenantRepository.findBySlugIgnoreCase("agendoou")
                .or(() -> tenantRepository.findBySlugIgnoreCase("estetica"))
                .or(() -> tenantRepository.findAll().stream().findFirst())
                .orElse(null);
    }

    public ClinicaTenant resolverTenantPorSlugOuAutenticado(String slug) {
        if (slug != null && !slug.isBlank()) {
            Optional<ClinicaTenant> tenantOpt = tenantRepository.findBySlugIgnoreCase(slug.trim());
            if (tenantOpt.isPresent()) {
                return tenantOpt.get();
            }
        }
        return getTenantDoUsuarioAutenticado();
    }

    public boolean isUsuarioMasterAutenticado() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) {
            return false;
        }
        if (auth.getPrincipal() instanceof Usuario usuario) {
            return usuario.getRole() == Role.ROLE_ADMIN
                    && (usuario.getTenant() == null || "admin@logistadigital.com.br".equalsIgnoreCase(usuario.getEmail()));
        }
        return false;
    }

    public boolean isAssinaturaTenantAtiva(ClinicaTenant tenant) {
        if (tenant == null) return true;
        String slug = tenant.getSlug();
        if ("agendoou".equalsIgnoreCase(slug) || "estetica".equalsIgnoreCase(slug)) {
            return true;
        }
        if (Boolean.FALSE.equals(tenant.getAtivo())) {
            return false;
        }
        com.estetica.model.Lojista lojista = (slug != null)
                ? lojistaRepository.findBySlugIgnoreCase(slug).orElse(null)
                : null;
        if (lojista != null && Boolean.FALSE.equals(lojista.getAtivo())) {
            return false;
        }
        String status = (lojista != null && lojista.getStatusPagamento() != null)
                ? lojista.getStatusPagamento()
                : tenant.getStatusPagamento();
        if ("ESTORNADO".equalsIgnoreCase(status) || "PENDENTE".equalsIgnoreCase(status)) {
            return false;
        }
        java.time.LocalDateTime vencimento = (lojista != null && lojista.getDataVencimento() != null)
                ? lojista.getDataVencimento()
                : tenant.getDataVencimento();
        if (vencimento != null && java.time.LocalDateTime.now().isAfter(vencimento)) {
            return false;
        }
        return true;
    }

    public void validarAssinaturaTenantAtiva(ClinicaTenant tenant) {
        if (!isAssinaturaTenantAtiva(tenant)) {
            throw new com.estetica.exception.RegraNegocioException(
                    "A agenda online deste estabelecimento está temporariamente indisponível. Entre em contato diretamente com o estabelecimento."
            );
        }
    }

    public void validarPertenceAoTenantAtual(ClinicaTenant entidadeTenant, String mensagemErro) {
        if (isUsuarioMasterAutenticado()) {
            return;
        }
        ClinicaTenant tenantAtual = getTenantDoUsuarioAutenticado();
        if (tenantAtual == null || entidadeTenant == null || !entidadeTenant.getId().equals(tenantAtual.getId())) {
            throw new com.estetica.exception.RegraNegocioException(mensagemErro);
        }
    }

    public String extrairSlugDaRequisicaoHttp() {
        if (httpServletRequest == null) return null;
        try {
            String host = httpServletRequest.getHeader("X-Forwarded-Host");
            if (host == null || host.isBlank()) {
                host = httpServletRequest.getHeader("Host");
            }
            if (host == null || host.isBlank()) {
                host = httpServletRequest.getHeader("Origin");
            }
            if (host == null) return null;

            host = host.toLowerCase().trim()
                    .replace("https://", "")
                    .replace("http://", "");

            int slashIdx = host.indexOf('/');
            if (slashIdx >= 0) host = host.substring(0, slashIdx);

            int colonIdx = host.indexOf(':');
            if (colonIdx >= 0) host = host.substring(0, colonIdx);

            if (host.endsWith(".agendoousistemas.com.br")) {
                String sub = host.substring(0, host.indexOf(".agendoousistemas.com.br")).trim();
                return (sub.isBlank() || sub.equals("www")) ? "agendoou" : sub;
            }

            if (host.endsWith(".logistadigital.com.br")) {
                String sub = host.substring(0, host.indexOf(".logistadigital.com.br")).trim();
                return (sub.isBlank() || sub.equals("www")) ? "agendoou" : sub;
            }

            if (host.equals("agendoousistemas.com.br") || host.equals("logistadigital.com.br") || host.equals("estetica.local") || host.equals("agendoou.local")) {
                return "agendoou";
            }

            if (!host.equals("localhost") && !host.equals("127.0.0.1") && !host.matches("^\\d+\\.\\d+\\.\\d+\\.\\d+$")) {
                return host;
            }
        } catch (Exception ignored) {}
        return null;
    }
}

