package com.stringtecnologia.data.venda

import org.springframework.data.jpa.repository.JpaRepository

interface VendaJpaRepository :
    JpaRepository<VendaEntity, Long>