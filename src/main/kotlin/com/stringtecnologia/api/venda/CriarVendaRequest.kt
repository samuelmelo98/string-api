package com.stringtecnologia.api.venda

import com.stringtecnologia.domain.venda.*

data class CriarVendaRequest(
    val tipoVenda: TipoVenda,
    val formaPagamento: FormaPagamento
)