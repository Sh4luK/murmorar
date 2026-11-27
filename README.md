# MürMorar

Sistema de gestão de aluguéis (console) em Java 17, persistência em JSON.

## Executar

```bash
mvn package
java -jar target/murmorar-1.0.0.jar                 # banco em data/murmorar.json
java -jar target/murmorar-1.0.0.jar /caminho/db.json
```

## Estrutura

| Pacote | Responsabilidade |
|---|---|
| `model` | Entidades e enums do diagrama de classes; regras puras (vigência, multa, fatura, recebimento) |
| `persistence` | `JsonStore`: arquivo único, lock de processo, gravação atômica (tmp + rename), rollback em exceção |
| `service` | Casos de uso: `CadastroPessoas`, `ImovelService`, `ContratoService`, `ServicoFaturamento` |
| `ui` | Menu de console |

## Decisões e desvios em relação ao diagrama

- Associações persistidas por id (`proprietarioId`, `imovelId`, `inquilinoId`, `contratoId`), não por objeto: evita ciclos e cópias duplicadas no JSON.
- `Imovel.estaAlugado/getContratoAtivo`, `Inquilino.getContratos/possuiContratoAtivo` e `Contrato.possuiFatura` ficaram nos serviços, porque dependem de outras coleções.
- CPF/RG únicos **por papel** (entre proprietários e entre inquilinos). O diagrama só restringe proprietários, o que deixaria inquilinos duplicados.
- Multa rescisória proporcional ao período restante (Lei 8.245/91, art. 4º):
  - `VALOR_FIXO`: valorMulta × dias restantes / dias totais.
  - `PERCENTUAL`: valorMulta% do valor total do contrato × dias restantes / dias totais.
- Vencimento da fatura: dia de início do contrato, limitado ao último dia do mês.
- Desocupação remove faturas em aberto de competências posteriores; se houver fatura paga posterior, é bloqueada.
- Recebimento parcial é rejeitado (o modelo só tem `Recebimento [0..1]`).

## Lacunas do modelo (não implementadas)

- `indiceReajuste` é armazenado mas não aplicado: falta tabela de índices e data-base do reajuste.
- A multa é calculada e exibida, mas não é cobrada em nenhuma fatura (não há entidade para isso).
- Sem cobrança pró-rata no primeiro/último mês.
