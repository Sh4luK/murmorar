package br.com.murmorar.service;

import br.com.murmorar.model.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

final class Fixtures {

    static final String CPF_A = "529.982.247-25";
    static final String CPF_B = "111.444.777-35";
    static final String CPF_C = "390.533.447-05";

    private Fixtures() {
    }

    static Proprietario proprietario(String cpf, String rg) {
        return new Proprietario("Ana", cpf, rg, LocalDate.of(1980, 5, 10), "ana@x.com", List.of("(11) 98888-7777"),
                new DadosBancarios("001", "1234", "56789-0", TipoConta.CORRENTE));
    }

    static Inquilino inquilino(String cpf, String rg) {
        return new Inquilino("Bruno", cpf, rg, LocalDate.of(1990, 1, 1), null, List.of());
    }

    static Imovel imovel(int proprietarioId) {
        return new Imovel(new Endereco("Rua A", "10", "Centro", "São Paulo", "sp"), 2, 1, 1, 3,
                Padrao.MEDIO, TipoImovel.RESIDENCIAL, 70.5, "Apto", proprietarioId);
    }

    static Contrato contrato(int imovelId, int inquilinoId, LocalDate inicio, int meses) {
        return new Contrato(imovelId, inquilinoId, new BigDecimal("1500"), inicio, meses,
                IndiceReajuste.IPCA, TipoMulta.VALOR_FIXO, new BigDecimal("4500"));
    }
}
