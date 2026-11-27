from datetime import date
from decimal import Decimal

from murmorar.modelo import (Contrato, DadosBancarios, Endereco, Imovel, IndiceReajuste, Inquilino, Padrao,
                             Proprietario, TipoConta, TipoImovel, TipoMulta)

CPF_A = "529.982.247-25"
CPF_B = "111.444.777-35"
CPF_C = "390.533.447-05"


def proprietario(cpf=CPF_A, rg="12.345.678-9"):
    return Proprietario(nome="Ana", cpf=cpf, rg=rg, data_nascimento=date(1980, 5, 10), email="ana@x.com",
                        telefones=["(11) 98888-7777"],
                        dados_bancarios=DadosBancarios(banco="001", agencia="1234", conta="56789-0",
                                                       tipo_conta=TipoConta.CORRENTE))


def inquilino(cpf=CPF_B, rg="98.765.432-1"):
    return Inquilino(nome="Bruno", cpf=cpf, rg=rg, data_nascimento=date(1990, 1, 1))


def imovel(proprietario_id):
    return Imovel(endereco=Endereco(rua="Rua A", numero="10", bairro="Centro", cidade="São Paulo", estado="sp"),
                  quartos=2, banheiros=1, vagas_garagem=1, andar=3, padrao=Padrao.MEDIO, tipo=TipoImovel.RESIDENCIAL,
                  area_construida=70.5, descricao="Apto", proprietario_id=proprietario_id)


def contrato(imovel_id=1, inquilino_id=1, inicio=date(2026, 1, 1), meses=12, valor="1500",
             tipo_multa=TipoMulta.VALOR_FIXO, multa="4500", indice=IndiceReajuste.IPCA):
    return Contrato(imovel_id=imovel_id, inquilino_id=inquilino_id, valor_mensal=Decimal(valor), data_inicio=inicio,
                    duracao_meses=meses, indice_reajuste=indice, tipo_multa=tipo_multa, valor_multa=Decimal(multa))
