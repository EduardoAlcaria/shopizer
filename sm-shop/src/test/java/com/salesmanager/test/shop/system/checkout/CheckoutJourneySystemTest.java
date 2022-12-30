package com.salesmanager.test.shop.system.checkout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.OK;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.junit.jupiter.SpringExtension;

import com.salesmanager.shop.application.ShopApplication;
import com.salesmanager.shop.model.catalog.product.ReadableProduct;
import com.salesmanager.shop.model.order.ReadableOrderTotalSummary;
import com.salesmanager.shop.model.order.total.ReadableOrderTotal;
import com.salesmanager.shop.model.shoppingcart.PersistableShoppingCartItem;
import com.salesmanager.shop.model.shoppingcart.ReadableShoppingCart;
import com.salesmanager.test.shop.common.ServicesTestSupport;

@SpringBootTest(classes = ShopApplication.class, webEnvironment = WebEnvironment.RANDOM_PORT)
@ExtendWith(SpringExtension.class)
class CheckoutJourneySystemTest extends ServicesTestSupport {

	private static final String VALID_COUPON = "Test1234";

	@Test
	@DisplayName("CT-S01 cliente adiciona produto e o carrinho totaliza preco vezes quantidade")
	void addingUnitsTotalsPriceTimesQuantity() {
		ReadableShoppingCart singleUnit = createCart(newProduct(), 1);
		ReadableShoppingCart threeUnits = createCart(newProduct(), 3);

		BigDecimal unitPrice = singleUnit.getSubtotal();
		assertThat(unitPrice).isPositive();
		assertThat(threeUnits.getQuantity()).isEqualTo(3);
		assertThat(threeUnits.getSubtotal()).isEqualByComparingTo(unitPrice.multiply(new BigDecimal(3)));
		assertThat(threeUnits.getTotal()).isEqualByComparingTo(threeUnits.getSubtotal());
	}

	@Test
	@DisplayName("CT-S02 cliente adiciona segundo produto e o subtotal acumula")
	void addingSecondProductAccumulatesSubtotal() {
		ReadableShoppingCart cart = createCart(newProduct(), 1);
		BigDecimal unitPrice = cart.getSubtotal();

		ReadableShoppingCart updated = addToCart(cart.getCode(), newProduct(), 2);

		assertThat(updated.getQuantity()).isEqualTo(3);
		assertThat(updated.getSubtotal()).isEqualByComparingTo(unitPrice.multiply(new BigDecimal(3)));
	}

	@Test
	@DisplayName("CT-S03 resumo do pedido do carrinho e coerente com o carrinho")
	void orderSummaryMatchesCart() {
		ReadableShoppingCart cart = createCart(newProduct(), 2);

		ResponseEntity<ReadableOrderTotalSummary> response = orderTotal(cart.getCode());

		assertThat(response.getStatusCode()).isEqualTo(OK);
		assertThat(line(response.getBody(), "order.total.subtotal")).isEqualByComparingTo(cart.getSubtotal());
		assertThat(line(response.getBody(), "order.total.total")).isEqualByComparingTo(cart.getTotal());
	}

	@Test
	@DisplayName("CT-S04 cupom inexistente nao altera o total do carrinho")
	void unknownCouponKeepsTotal() {
		ReadableShoppingCart cart = createCart(newProduct(), 2);

		ResponseEntity<ReadableShoppingCart> response = applyCoupon(cart.getCode(), "NAOEXISTE");

		assertThat(response.getStatusCode()).isEqualTo(CREATED);
		assertThat(response.getBody().getTotal()).isEqualByComparingTo(cart.getTotal());
	}

	@Test
	@DisplayName("CT-S05 resumo de carrinho inexistente retorna 404")
	void orderSummaryOfUnknownCartIsNotFound() {
		ResponseEntity<ReadableOrderTotalSummary> response = orderTotal("carrinho-inexistente");

		assertThat(response.getStatusCode()).isEqualTo(NOT_FOUND);
	}

	@Test
	@Tag("defeito")
	@DisplayName("CT-S06 cupom em carrinho inexistente retorna 404")
	void couponOnUnknownCartIsNotFound() {
		ResponseEntity<ReadableShoppingCart> response = applyCoupon("carrinho-inexistente", VALID_COUPON);

		assertThat(response.getStatusCode()).isEqualTo(NOT_FOUND);
	}

	@Test
	@Tag("defeito")
	@DisplayName("CT-S07 cupom valido concede 10% de desconto no carrinho")
	void validCouponGivesTenPercentOff() {
		ReadableShoppingCart cart = createCart(newProduct(), 2);

		ResponseEntity<ReadableShoppingCart> response = applyCoupon(cart.getCode(), VALID_COUPON);

		BigDecimal expected = cart.getSubtotal().multiply(new BigDecimal("0.90")).setScale(2, RoundingMode.HALF_UP);
		assertThat(response.getStatusCode()).isEqualTo(CREATED);
		assertThat(response.getBody().getTotal()).isEqualByComparingTo(expected);
	}

	@Test
	@Tag("defeito")
	@DisplayName("CT-S08 resumo do pedido considera o cupom aplicado ao carrinho")
	void orderSummaryHonoursCartCoupon() {
		ReadableShoppingCart cart = createCart(newProduct(), 2);
		ReadableShoppingCart discounted = applyCoupon(cart.getCode(), VALID_COUPON).getBody();

		ResponseEntity<ReadableOrderTotalSummary> response = orderTotal(cart.getCode());

		assertThat(discounted.getTotal()).isLessThan(cart.getTotal());
		assertThat(line(response.getBody(), "order.total.total")).isEqualByComparingTo(discounted.getTotal());
	}

	private ReadableProduct newProduct() {
		return sampleProduct("chk" + UUID.randomUUID().toString().substring(0, 8));
	}

	private ReadableShoppingCart createCart(ReadableProduct product, int quantity) {
		ResponseEntity<ReadableShoppingCart> response = testRestTemplate.postForEntity("/api/v1/cart/",
				new HttpEntity<>(cartItem(product, quantity), getHeader()), ReadableShoppingCart.class);
		assertThat(response.getStatusCode()).isEqualTo(CREATED);
		return response.getBody();
	}

	private ReadableShoppingCart addToCart(String cartCode, ReadableProduct product, int quantity) {
		ResponseEntity<ReadableShoppingCart> response = testRestTemplate.exchange("/api/v1/cart/" + cartCode,
				HttpMethod.PUT, new HttpEntity<>(cartItem(product, quantity), getHeader()), ReadableShoppingCart.class);
		assertThat(response.getStatusCode()).isEqualTo(CREATED);
		return response.getBody();
	}

	private ResponseEntity<ReadableShoppingCart> applyCoupon(String cartCode, String coupon) {
		return testRestTemplate.postForEntity("/api/v1/cart/" + cartCode + "/promo/" + coupon,
				new HttpEntity<>(getHeader()), ReadableShoppingCart.class);
	}

	private ResponseEntity<ReadableOrderTotalSummary> orderTotal(String cartCode) {
		return testRestTemplate.exchange("/api/v1/cart/" + cartCode + "/total", HttpMethod.GET,
				new HttpEntity<>(getHeader()), ReadableOrderTotalSummary.class);
	}

	private PersistableShoppingCartItem cartItem(ReadableProduct product, int quantity) {
		PersistableShoppingCartItem item = new PersistableShoppingCartItem();
		item.setProduct(product.getSku());
		item.setQuantity(quantity);
		return item;
	}

	private BigDecimal line(ReadableOrderTotalSummary summary, String code) {
		return summary.getTotals().stream().filter(t -> code.equals(t.getCode())).map(ReadableOrderTotal::getValue)
				.findFirst().orElseThrow();
	}
}
