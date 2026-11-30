package com.example.invoice_dto;

import java.math.BigDecimal;

public class InvoiceResponseDTO {

	 private Long invoiceId;
	    private String invoiceNumber;
	    private String invoiceName;
	    private BigDecimal invoiceAmount;
	    private Long poId;
	    private Long supplierId;
	    private String status;

	    public Long getInvoiceId() {
	        return invoiceId;
	    }

	    public void setInvoiceId(Long invoiceId) {
	        this.invoiceId = invoiceId;
	    }

	    public String getInvoiceNumber() {
	        return invoiceNumber;
	    }

	    public void setInvoiceNumber(String invoiceNumber) {
	        this.invoiceNumber = invoiceNumber;
	    }

	    public String getInvoiceName() {
	        return invoiceName;
	    }

	    public void setInvoiceName(String invoiceName) {
	        this.invoiceName = invoiceName;
	    }

	    public BigDecimal getInvoiceAmount() {
	        return invoiceAmount;
	    }

	    public void setInvoiceAmount(BigDecimal invoiceAmount) {
	        this.invoiceAmount = invoiceAmount;
	    }

	    public Long getPoId() {
	        return poId;
	    }

	    public void setPoId(Long poId) {
	        this.poId = poId;
	    }

	    public Long getSupplierId() {
	        return supplierId;
	    }

	    public void setSupplierId(Long supplierId) {
	        this.supplierId = supplierId;
	    }

	    public String getStatus() {
	        return status;
	    }

	    public void setStatus(String status) {
	        this.status = status;
	    }
}
