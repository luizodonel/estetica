package com.estetica.repository;

import com.estetica.model.Lojista;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface LojistaRepository extends JpaRepository<Lojista, Long> {

    Optional<Lojista> findBySlug(String slug);

    Optional<Lojista> findBySlugIgnoreCase(String slug);

    Optional<Lojista> findByEmail(String email);

    Optional<Lojista> findByEmailIgnoreCase(String email);

    Optional<Lojista> findByLoginIgnoreCase(String login);

    Optional<Lojista> findByTelefoneWhatsApp(String telefoneWhatsApp);

    Optional<Lojista> findByAsaasPaymentId(String asaasPaymentId);

    Optional<Lojista> findByRenovacaoPaymentId(String renovacaoPaymentId);

    @org.springframework.data.jpa.repository.Query("SELECT l FROM Lojista l WHERE l.asaasPaymentId = :paymentId OR l.renovacaoPaymentId = :paymentId OR l.asaasSubscriptionId = :paymentId")
    Optional<Lojista> findByQualquerPaymentId(@org.springframework.data.repository.query.Param("paymentId") String paymentId);

    boolean existsBySlugIgnoreCase(String slug);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByLoginIgnoreCase(String login);

    boolean existsByTelefoneWhatsApp(String telefoneWhatsApp);

    boolean existsByCpfCnpj(String cpfCnpj);

    boolean existsByNomeEmpresaIgnoreCase(String nomeEmpresa);

    boolean existsByDeviceFingerprint(String deviceFingerprint);

    boolean existsByIpCadastro(String ipCadastro);
}

