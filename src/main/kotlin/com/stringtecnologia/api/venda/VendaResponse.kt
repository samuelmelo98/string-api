package com.stringtecnologia.api.venda

import com.stringtecnologia.domain.venda.*
import java.time.Instant

data class VendaResponse(
    val id: Long,
    val tipoVenda: TipoVenda,
    val formaPagamento: FormaPagamento,
    val dataVenda: Instant
)
