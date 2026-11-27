# MürMorar

Sistema de gestão de aluguéis em Python (console), com banco de dados em JSON.
Só usa a biblioteca padrão (Python 3.10+), então não há nada para instalar.

## Executar

```bash
python -m murmorar                  # banco em data/murmorar.json
python -m murmorar caminho/db.json
python -m unittest                  # testes
```

## Estrutura

| Arquivo | Responsabilidade |
|---|---|
| `murmorar/modelo.py` | Classes e enums do diagrama de classes, com as regras de vigência, multa, reajuste, fatura e recebimento |
| `murmorar/validacao.py` | CPF (dígitos verificadores), RG, e-mail, UF, maioridade |
| `murmorar/banco.py` | Banco JSON: arquivo único, lock, gravação atômica, rollback em caso de erro |
| `murmorar/servicos.py` | Casos de uso do diagrama de casos de uso |
| `murmorar/console.py` | Menus |

## Casos de uso → código

| Caso de uso | Onde |
|---|---|
| Manter Proprietário / Inquilino (+ Validar CPF/RG Únicos) | `CadastroPessoas` |
| Manter Imóvel / Consultar Imóveis Disponíveis/Alugados | `ServicoImoveis` |
| Registrar Contrato (+ Verificar Disponibilidade) | `ServicoContratos.registrar` |
| Registrar Desocupação (+ Calcular Multa Rescisória) | `ServicoContratos.registrar_desocupacao` |
| Gerar Faturas (+ Selecionar Competência e Escopo, Verificar Fatura Existente) | `ServicoFaturamento.gerar_faturas` / `gerar_fatura` |
| Registrar Recebimento | `ServicoFaturamento.registrar_recebimento` |
| Consultar Contratos e Faturas | menus Contratos → Detalhar e Faturas → Listar |

## Correções em relação aos diagramas

1. **CPF/RG únicos também entre inquilinos** (o diagrama só restringia proprietários). A unicidade vale por papel: a mesma pessoa pode ser proprietária e inquilina.
2. **Associações salvas por id** (`proprietario_id`, `imovel_id`...), não como objetos aninhados, para evitar dados duplicados no JSON. `esta_alugado`, `get_contratos` e `possui_fatura` ficam nos serviços.
3. **Reajuste anual aplicado**: novo menu *Índices de reajuste* (% acumulado em 12 meses). A cada aniversário do contrato aplica o índice do mês anterior. Se o índice não estiver cadastrado, a fatura fica como pendente.
4. **Multa rescisória cobrada**: proporcional ao período restante (Lei 8.245/91, art. 4º) e lançada na fatura do mês da saída (`valor_aluguel + valor_multa = valor_total`).
   - `VALOR_FIXO`: valor × dias restantes / dias totais.
   - `PERCENTUAL`: % do valor total do contrato × dias restantes / dias totais.
5. **Pró-rata**: no primeiro e no último mês cobra só os dias ocupados.
6. **Vencimento**: novo campo `dia_vencimento` (1–28). Vence no mês seguinte à competência (aluguel pago vencido, Lei 8.245/91, art. 42).
7. **Desocupação consistente**: remove faturas em aberto posteriores, recalcula a fatura do mês da saída e é bloqueada se houver fatura paga posterior.
8. Proprietário não pode alugar o próprio imóvel; pessoas devem ser maiores de 18 anos.

## Limitação mantida

O diagrama prevê no máximo um recebimento por fatura (`Recebimento [0..1]`), então pagamento parcial é recusado.
