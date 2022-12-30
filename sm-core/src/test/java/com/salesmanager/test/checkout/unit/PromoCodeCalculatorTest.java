package com.salesmanager.test.checkout.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

import com.salesmanager.core.business.configuration.DroolsBeanFactory;
import com.salesmanager.core.business.modules.order.total.PromoCodeCalculatorModule;
import com.salesmanager.core.business.services.catalog.pricing.PricingService;
import com.salesmanager.core.model.catalog.product.Product;
import com.salesmanager.core.model.catalog.product.price.FinalPrice;
import com.salesmanager.core.model.customer.Customer;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.order.OrderSummary;
import com.salesmanager.core.model.order.OrderTotal;
import com.salesmanager.core.model.shoppingcart.ShoppingCartItem;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PromoCodeCalculatorTest {

	private static final String VALID_COUPON = "Test1234";

	@Mock
	private PricingService pricingService;

	private PromoCodeCalculatorModule module;

	private final MerchantStore store = new MerchantStore();
	private final Customer customer = new Customer();
	private final Product product = new Product();

	@BeforeEach
	void setUp() throws Exception {
		module = new PromoCodeCalculatorModule();
		ReflectionTestUtils.setField(module, "droolsBeanFactory", new DroolsBeanFactory());
		ReflectionTestUtils.setField(module, "pricingService", pricingService);
		FinalPrice price = new FinalPrice();
		price.setFinalPrice(new BigDecimal("100.00"));
		when(pricingService.calculateProductPrice(any(Product.class))).thenReturn(price);
	}

	@ParameterizedTest
	@ValueSource(strings = { "", "   " })
	@DisplayName("CT-U28 pedido sem cupom nao gera desconto")
	void blankCouponProducesNoDiscount(String coupon) throws Exception {
		OrderTotal discount = module.caculateProductPiceVariation(summary(coupon), item(1), product, customer, store);

		assertThat(discount).isNull();
	}

	@Test
	@DisplayName("CT-U29 cupom inexistente nao gera desconto")
	void unknownCouponProducesNoDiscount() throws Exception {
		OrderTotal discount = module.caculateProductPiceVariation(summary("NAOEXISTE"), item(1), product, customer, store);

		assertThat(discount).isNull();
	}

	@Test
	@DisplayName("CT-U30 cupom com caixa diferente nao e reconhecido")
	void couponIsCaseSensitive() throws Exception {
		OrderTotal discount = module.caculateProductPiceVariation(summary("test1234"), item(1), product, customer, store);

		assertThat(discount).isNull();
	}

	@Test
	@DisplayName("CT-U31 resumo nulo e rejeitado")
	void nullSummaryIsRejected() {
		assertThatThrownBy(() -> module.caculateProductPiceVariation(null, item(1), product, customer, store))
				.isInstanceOf(NullPointerException.class);
	}

	@Test
	@DisplayName("CT-U32 loja nula e rejeitada")
	void nullStoreIsRejected() {
		assertThatThrownBy(() -> module.caculateProductPiceVariation(summary(VALID_COUPON), item(1), product, customer, null))
				.isInstanceOf(NullPointerException.class);
	}

	@Test
	@Tag("defeito")
	@DisplayName("CT-U33 cupom valido concede 10% sobre preco vezes quantidade")
	void validCouponGivesTenPercentPerUnit() throws Exception {
		OrderTotal discount = module.caculateProductPiceVariation(summary(VALID_COUPON), item(3), product, customer, store);

		assertThat(discount).isNotNull();
		assertThat(discount.getValue()).isEqualByComparingTo("30.00");
		assertThat(discount.getText()).isEqualTo(VALID_COUPON);
	}

	private OrderSummary summary(String coupon) {
		OrderSummary summary = new OrderSummary();
		summary.setPromoCode(coupon);
		return summary;
	}

	private ShoppingCartItem item(int quantity) {
		ShoppingCartItem item = new ShoppingCartItem(product);
		item.setQuantity(quantity);
		return item;
	}
}
