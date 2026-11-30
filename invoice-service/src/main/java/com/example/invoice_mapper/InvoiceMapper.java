
package com.example.invoice_mapper;

import org.springframework.stereotype.Component;

import com.example.invoice_dto.InvoiceRequestDTO;
import com.example.invoice_dto.InvoiceResponseDTO;
import com.example.invoice_model.Invoice;

@Component
public class InvoiceMapper {

    // Request DTO -> Entity
    public Invoice toEntity(InvoiceRequestDTO request) {

        Invoice invoice = new Invoice(
            request.getInvoiceNumber(),
            request.getInvoiceName(),
            request.getInvoiceDescription(),
            request.getInvoiceAmount(),
            request.getPoId(),
            request.getSupplierId()
        );

        return invoice;
    }

    // Entity -> Response DTO
    public InvoiceResponseDTO toResponseDTO(Invoice invoice) {

        InvoiceResponseDTO response = new InvoiceResponseDTO();

        response.setInvoiceId(invoice.getInvoiceId());
        response.setInvoiceNumber(invoice.getInvoiceNumber());
        response.setInvoiceName(invoice.getInvoiceName());
        response.setInvoiceAmount(invoice.getInvoiceAmount());
        response.setPoId(invoice.getPoId());
        response.setSupplierId(invoice.getSupplierId());
        response.setStatus("CREATED");

        return response;
    }
}
