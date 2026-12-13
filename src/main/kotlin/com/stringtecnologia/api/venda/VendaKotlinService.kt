package com.stringtecnologia.api.venda

import com.stringtecnologia.data.venda.*
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException
import java.time.Instant

@Service
class VendaKotlinService(
    private val repository: VendaJpaRepository
) {

    @Transactional
    fun criar(request: CriarVendaRequest): VendaResponse {

        val venda = VendaEntity(
            tipoVenda = request.tipoVenda,
            formaPagamento = request.formaPagamento,
            dataVenda = Instant.now()
        )

        val salva = repository.save(venda)

        return salva.toResponse()
    }

    @Transactional(readOnly = true)
    fun buscar(id: Long): VendaResponse {
        val venda = repository.findById(id)
            .orElseThrow {
                ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Venda não encontrada"
                )
            }

        return venda.toResponse()
    }

    private fun VendaEntity.toResponse() = VendaResponse(
        id = requireNotNull(id),
        tipoVenda = tipoVenda,
        formaPagamento = formaPagamento,
        dataVenda = dataVenda
    )
}