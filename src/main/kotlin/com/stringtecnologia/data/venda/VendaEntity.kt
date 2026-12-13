package com.stringtecnologia.data.venda

import com.stringtecnologia.domain.venda.FormaPagamento
import com.stringtecnologia.domain.venda.TipoVenda
import jakarta.persistence.*
import org.hibernate.annotations.JdbcTypeCode
import org.hibernate.type.SqlTypes
import java.time.Instant

@Entity
@Table(name = "tb_venda_kotlin")
class VendaEntity(

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_venda", nullable = false, length = 20)
    var tipoVenda: TipoVenda,

    @Enumerated(EnumType.STRING)
    @Column(name = "forma_pagamento", nullable = false, length = 20)
    var formaPagamento: FormaPagamento,

    @JdbcTypeCode(SqlTypes.TIMESTAMP_WITH_TIMEZONE)
    @Column(name = "data_venda", nullable = false, updatable = false)
    var dataVenda: Instant

) {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    var id: Long? = null
}