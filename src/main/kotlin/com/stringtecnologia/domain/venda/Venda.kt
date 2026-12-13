package com.stringtecnologia.domain.venda

import java.time.Instant

data class Venda(
    val id: Long,
    val tipoVenda: TipoVenda,
    val formaPagamento: FormaPagamento,
    val dataVenda: Instant
)