package com.example.invoice_repository;


import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.example.invoice_model.Invoice;

@Repository
public interface InvoiceRepository extends JpaRepository<Invoice, Long> {

	public boolean existsByInvoiceNumber(String num);
    public List<Invoice> findByPoIdAndSupplierId(Long poId, Long sid);
}
