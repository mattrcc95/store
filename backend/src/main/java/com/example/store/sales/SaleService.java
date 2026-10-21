package com.example.store.sales;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class SaleService {

	private final SaleDao saleDao;

	public SaleService(SaleDao saleDao) {
		this.saleDao = saleDao;
	}

	public SaleResponse findById(UUID id) {
		return SaleResponse.from(saleDao.getWithLinesById(id));
	}

}
