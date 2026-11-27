package com.mouramateus.financial.finance_api;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

// jwt-secret não tem mais valor padrão em application.yml; aqui vai um de teste.
@SpringBootTest(properties = "app.jwt-secret=VEVTVC1PTkxZLUpXVC1TRUNSRVQtRk9SLVVOSVQtVEVTVFMtMDEyMzQ1Njc4OQ==")
class FinanceApiApplicationTests {

	@Test
	void contextLoads() {
	}

}
