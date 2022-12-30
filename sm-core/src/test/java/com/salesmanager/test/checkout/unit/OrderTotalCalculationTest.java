package com.salesmanager.test.checkout.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

import com.salesmanager.core.business.repositories.order.OrderRepository;
import com.salesmanager.core.business.services.order.OrderServiceImpl;
import com.salesmanager.core.business.services.order.ordertotal.OrderTotalService;
import com.salesmanager.core.business.services.shipping.ShippingService;
import com.salesmanager.core.business.services.tax.TaxService;
import com.salesmanager.core.model.catalog.product.Product;
import com.salesmanager.core.model.customer.Customer;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.order.OrderSummary;
import com.salesmanager.core.model.order.OrderSummaryType;
import com.salesmanager.core.model.order.OrderTotal;
import com.salesmanager.core.model.order.OrderTotalSummary;
import com.salesmanager.core.model.order.OrderTotalType;
import com.salesmanager.core.model.order.RebatesOrderTotalVariation;
import com.salesmanager.core.model.reference.language.Language;
import com.salesmanager.core.model.shipping.ShippingConfiguration;
import com.salesmanager.core.model.shipping.ShippingSummary;
import com.salesmanager.core.model.shoppingcart.ShoppingCartItem;
import com.salesmanager.core.model.tax.TaxItem;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class OrderTotalCalculationTest {

	@Mock
	private OrderRepository orderRepository;

	@Mock
	private OrderTotalService orderTotalService;

	@Mock
	private ShippingService shippingService;

	@Mock
	private TaxService taxService;

	private OrderServiceImpl orderService;

	private final MerchantStore store = new MerchantStore();
	private final Customer customer = new Customer();
	private final Language language = new Language("en");

	@BeforeEach
	void setUp() throws Exception {
		orderService = new OrderServiceImpl(orderRepository);
		ReflectionTestUtils.setField(orderService, "orderTotalService", orderTotalService);
		ReflectionTestUtils.setField(orderService, "shippingService", shippingService);
		ReflectionTestUtils.setField(orderService, "taxService", taxService);
		when(orderTotalService.findOrderTotalVariation(any(), any(), any(), any()))
				.thenReturn(new RebatesOrderTotalVariation());
		when(taxService.calculateTax(any(), any(), any(), any())).thenReturn(null);
		when(shippingService.getShippingConfiguration(any())).thenReturn(new ShippingConfiguration());
	}

	@Test
	@DisplayName("CT-U15 subtotal e a soma de preco vezes quantidade de cada item")
	void subtotalIsSumOfPriceTimesQuantity() throws Exception {
		OrderTotalSummary result = orderService.caculateOrderTotal(
				summary(item("50.00", 2), item("30.00", 1)), customer, store, language);

		assertThat(result.getSubTotal()).isEqualByComparingTo("130.00");
		assertThat(result.getTotal()).isEqualByComparingTo("130.00");
		assertThat(result.getTaxTotal()).isNull();
	}

	@Test
	@DisplayName("CT-U16 subtotal de cada item e registrado no item")
	void itemSubtotalIsStoredOnItem() throws Exception {
		ShoppingCartItem item = item("19.99", 3);

		orderService.caculateOrderTotal(summary(item), customer, store, language);

		assertThat(item.getSubTotal()).isEqualByComparingTo("59.97");
	}

	@ParameterizedTest
	@EnumSource(OrderSummaryType.class)
	@DisplayName("CT-U17 desconto promocional e abatido do subtotal")
	void promotionalDiscountReducesSubtotal(OrderSummaryType type) throws Exception {
		discount("13.00");
		OrderSummary summary = summary(item("50.00", 2), item("30.00", 1));
		summary.setOrderSummaryType(type);

		OrderTotalSummary result = orderService.caculateOrderTotal(summary, customer, store, language);

		assertThat(result.getSubTotal()).isEqualByComparingTo("117.00");
		assertThat(result.getTotal()).isEqualByComparingTo("117.00");
		assertThat(result.getTotals()).extracting(OrderTotal::getOrderTotalCode).contains("order.total.discount");
	}

	@Test
	@DisplayName("CT-U18 frete pago e somado ao total")
	void paidShippingIsAddedToTotal() throws Exception {
		OrderSummary summary = summary(item("100.00", 1));
		summary.setShippingSummary(shipping("15.00", null, false));

		OrderTotalSummary result = orderService.caculateOrderTotal(summary, customer, store, language);

		assertThat(result.getTotal()).isEqualByComparingTo("115.00");
		assertThat(line(result, OrderTotalType.SHIPPING).getValue()).isEqualByComparingTo("15.00");
	}

	@Test
	@DisplayName("CT-U19 frete gratis zera a linha de frete")
	void freeShippingIsZero() throws Exception {
		OrderSummary summary = summary(item("100.00", 1));
		summary.setShippingSummary(shipping("15.00", null, true));

		OrderTotalSummary result = orderService.caculateOrderTotal(summary, customer, store, language);

		assertThat(result.getTotal()).isEqualByComparingTo("100.00");
		assertThat(line(result, OrderTotalType.SHIPPING).getValue()).isEqualByComparingTo("0");
	}

	@Test
	@DisplayName("CT-U20 taxa de manuseio cobrada quando a loja tem taxa configurada")
	void handlingFeeChargedWhenStoreHasFee() throws Exception {
		handlingFee("5.00");
		OrderSummary summary = summary(item("100.00", 1));
		summary.setShippingSummary(shipping("15.00", "5.00", false));

		OrderTotalSummary result = orderService.caculateOrderTotal(summary, customer, store, language);

		assertThat(result.getTotal()).isEqualByComparingTo("120.00");
		assertThat(line(result, OrderTotalType.HANDLING).getValue()).isEqualByComparingTo("5.00");
	}

	@Test
	@DisplayName("CT-U21 taxa de manuseio ignorada quando a loja nao tem taxa configurada")
	void handlingFeeIgnoredWhenStoreHasNoFee() throws Exception {
		handlingFee("0");
		OrderSummary summary = summary(item("100.00", 1));
		summary.setShippingSummary(shipping("15.00", "5.00", false));

		OrderTotalSummary result = orderService.caculateOrderTotal(summary, customer, store, language);

		assertThat(result.getTotal()).isEqualByComparingTo("115.00");
		assertThat(types(result)).doesNotContain(OrderTotalType.HANDLING);
	}

	@Test
	@DisplayName("CT-U22 impostos sao somados ao total e ao total de impostos")
	void taxesAreAddedToTotal() throws Exception {
		when(taxService.calculateTax(any(), any(), any(), any()))
				.thenReturn(Arrays.asList(tax("GST", "5.00"), tax("PST", "8.40")));

		OrderTotalSummary result = orderService.caculateOrderTotal(summary(item("100.00", 1)), customer, store, language);

		assertThat(result.getTaxTotal()).isEqualByComparingTo("13.40");
		assertThat(result.getTotal()).isEqualByComparingTo("113.40");
	}

	@Test
	@DisplayName("CT-U23 jornada completa: itens, cupom, frete, manuseio e imposto")
	void fullCheckoutTotal() throws Exception {
		discount("20.00");
		handlingFee("5.00");
		when(taxService.calculateTax(any(), any(), any(), any()))
				.thenReturn(Collections.singletonList(tax("ICMS", "21.50")));
		OrderSummary summary = summary(item("100.00", 2));
		summary.setShippingSummary(shipping("10.00", "5.00", false));

		OrderTotalSummary result = orderService.caculateOrderTotal(summary, customer, store, language);

		assertThat(result.getSubTotal()).isEqualByComparingTo("180.00");
		assertThat(result.getTotal()).isEqualByComparingTo("216.50");
		assertThat(types(result)).containsExactly(OrderTotalType.SUBTOTAL, OrderTotalType.SUBTOTAL,
				OrderTotalType.SHIPPING, OrderTotalType.HANDLING, OrderTotalType.TAX, OrderTotalType.TOTAL);
	}

	@Test
	@DisplayName("CT-U24 linhas do resumo seguem a ordem de exibicao")
	void totalsKeepDisplayOrder() throws Exception {
		handlingFee("5.00");
		when(taxService.calculateTax(any(), any(), any(), any()))
				.thenReturn(Collections.singletonList(tax("ICMS", "1.00")));
		OrderSummary summary = summary(item("10.00", 1));
		summary.setShippingSummary(shipping("1.00", "1.00", false));

		OrderTotalSummary result = orderService.caculateOrderTotal(summary, customer, store, language);

		assertThat(result.getTotals()).extracting(OrderTotal::getSortOrder).isSorted();
		assertThat(result.getTotals().get(result.getTotals().size() - 1).getOrderTotalType())
				.isEqualTo(OrderTotalType.TOTAL);
	}

	@Test
	@DisplayName("CT-U25 sem frete informado nao consulta configuracao de frete")
	void noShippingSummarySkipsShippingConfiguration() throws Exception {
		OrderTotalSummary result = orderService.caculateOrderTotal(summary(item("10.00", 1)), customer, store, language);

		assertThat(types(result)).doesNotContain(OrderTotalType.SHIPPING);
		verify(shippingService, never()).getShippingConfiguration(any());
	}

	@Test
	@DisplayName("CT-U26 resumo nulo e rejeitado")
	void nullSummaryIsRejected() {
		assertThatThrownBy(() -> orderService.caculateOrderTotal(null, customer, store, language))
				.isInstanceOf(NullPointerException.class);
	}

	@Test
	@DisplayName("CT-U27 cliente nulo e rejeitado")
	void nullCustomerIsRejected() {
		assertThatThrownBy(() -> orderService.caculateOrderTotal(summary(item("10.00", 1)), null, store, language))
				.isInstanceOf(NullPointerException.class);
	}

	private void discount(String value) throws Exception {
		OrderTotal discount = new OrderTotal();
		discount.setOrderTotalCode("order.total.discount");
		discount.setOrderTotalType(OrderTotalType.SUBTOTAL);
		discount.setValue(new BigDecimal(value));
		RebatesOrderTotalVariation variation = new RebatesOrderTotalVariation();
		variation.setVariations(new ArrayList<>(Collections.singletonList(discount)));
		when(orderTotalService.findOrderTotalVariation(any(), any(), any(), any())).thenReturn(variation);
	}

	private void handlingFee(String value) throws Exception {
		ShippingConfiguration configuration = new ShippingConfiguration();
		configuration.setHandlingFees(new BigDecimal(value));
		when(shippingService.getShippingConfiguration(any())).thenReturn(configuration);
	}

	private OrderSummary summary(ShoppingCartItem... items) {
		OrderSummary summary = new OrderSummary();
		summary.setOrderSummaryType(OrderSummaryType.ORDERTOTAL);
		summary.setProducts(new ArrayList<>(Arrays.asList(items)));
		return summary;
	}

	private ShoppingCartItem item(String price, int quantity) {
		ShoppingCartItem item = new ShoppingCartItem(new Product());
		item.setItemPrice(new BigDecimal(price));
		item.setQuantity(quantity);
		return item;
	}

	private ShippingSummary shipping(String shipping, String handling, boolean free) {
		ShippingSummary shippingSummary = new ShippingSummary();
		shippingSummary.setShipping(new BigDecimal(shipping));
		shippingSummary.setHandling(handling == null ? null : new BigDecimal(handling));
		shippingSummary.setFreeShipping(free);
		return shippingSummary;
	}

	private TaxItem tax(String label, String value) {
		TaxItem tax = new TaxItem();
		tax.setLabel(label);
		tax.setItemPrice(new BigDecimal(value));
		return tax;
	}

	private OrderTotal line(OrderTotalSummary summary, OrderTotalType type) {
		return summary.getTotals().stream().filter(t -> t.getOrderTotalType() == type).findFirst().orElseThrow();
	}

	private List<OrderTotalType> types(OrderTotalSummary summary) {
		return summary.getTotals().stream().map(OrderTotal::getOrderTotalType).collect(Collectors.toList());
	}
}
