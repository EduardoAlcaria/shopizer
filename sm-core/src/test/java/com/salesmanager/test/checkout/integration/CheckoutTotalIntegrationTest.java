package com.salesmanager.test.checkout.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import javax.inject.Inject;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.test.context.transaction.BeforeTransaction;
import org.springframework.transaction.annotation.Transactional;

import com.salesmanager.core.business.services.catalog.pricing.PricingService;
import com.salesmanager.core.business.services.catalog.product.ProductService;
import com.salesmanager.core.business.services.catalog.product.type.ProductTypeService;
import com.salesmanager.core.business.services.merchant.MerchantStoreService;
import com.salesmanager.core.business.services.order.OrderService;
import com.salesmanager.core.business.services.reference.country.CountryService;
import com.salesmanager.core.business.services.reference.init.InitializationDatabase;
import com.salesmanager.core.business.services.reference.language.LanguageService;
import com.salesmanager.core.business.services.reference.zone.ZoneService;
import com.salesmanager.core.business.services.tax.TaxClassService;
import com.salesmanager.core.business.services.tax.TaxRateService;
import com.salesmanager.core.business.services.tax.TaxService;
import com.salesmanager.core.model.catalog.product.Product;
import com.salesmanager.core.model.catalog.product.availability.ProductAvailability;
import com.salesmanager.core.model.catalog.product.description.ProductDescription;
import com.salesmanager.core.model.catalog.product.price.ProductPrice;
import com.salesmanager.core.model.catalog.product.price.ProductPriceDescription;
import com.salesmanager.core.model.catalog.product.type.ProductType;
import com.salesmanager.core.model.common.Billing;
import com.salesmanager.core.model.customer.Customer;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.order.OrderSummary;
import com.salesmanager.core.model.order.OrderSummaryType;
import com.salesmanager.core.model.order.OrderTotalSummary;
import com.salesmanager.core.model.reference.country.Country;
import com.salesmanager.core.model.reference.language.Language;
import com.salesmanager.core.model.reference.zone.Zone;
import com.salesmanager.core.model.shipping.ShippingSummary;
import com.salesmanager.core.model.shoppingcart.ShoppingCartItem;
import com.salesmanager.core.model.tax.TaxConfiguration;
import com.salesmanager.core.model.tax.TaxItem;
import com.salesmanager.core.model.tax.taxclass.TaxClass;
import com.salesmanager.core.model.tax.taxrate.TaxRate;
import com.salesmanager.core.model.tax.taxrate.TaxRateDescription;
import com.salesmanager.test.configuration.ConfigurationTest;

@SpringBootTest(classes = ConfigurationTest.class)
@ExtendWith(SpringExtension.class)
@Transactional
class CheckoutTotalIntegrationTest {

	@Inject
	private InitializationDatabase initializationDatabase;

	@Inject
	private MerchantStoreService merchantService;

	@Inject
	private LanguageService languageService;

	@Inject
	private CountryService countryService;

	@Inject
	private ZoneService zoneService;

	@Inject
	private ProductService productService;

	@Inject
	private PricingService pricingService;

	@Inject
	private OrderService orderService;

	@Inject
	private TaxService taxService;

	@Inject
	private TaxRateService taxRateService;

	@Inject
	private TaxClassService taxClassService;

	@Inject
	private ProductTypeService productTypeService;

	private MerchantStore store;
	private Language english;
	private Country canada;
	private Zone quebec;
	private Zone ontario;
	private TaxClass defaultTaxClass;

	@BeforeTransaction
	void populateReferenceData() throws Exception {
		if (initializationDatabase.isEmpty()) {
			initializationDatabase.populate("TEST");
		}
	}

	@BeforeEach
	void prepareCatalogAndTaxes() throws Exception {
		store = merchantService.getByCode(MerchantStore.DEFAULT_STORE);
		english = languageService.getByCode("en");
		canada = countryService.getByCode("CA");
		quebec = zoneService.getByCode("QC");
		ontario = zoneService.getByCode("ON");
		defaultTaxClass = taxClassService.getByCode(TaxClass.DEFAULT_TAX_CLASS, store);
		taxService.saveTaxConfiguration(new TaxConfiguration(), store);
		persistRate("GST", "5", null, false, defaultTaxClass);
		persistRate("QST", "10", quebec, false, defaultTaxClass);
	}

	@Test
	@Tag("defeito")
	@DisplayName("CT-I01 configuracao de imposto e persistida e recuperada")
	void taxConfigurationIsPersistedAndRestored() throws Exception {
		TaxConfiguration configuration = new TaxConfiguration();
		configuration.setCollectTaxIfDifferentProvinceOfStoreCountry(false);
		taxService.saveTaxConfiguration(configuration, store);

		TaxConfiguration restored = taxService.getTaxConfiguration(store);

		assertThat(restored.isCollectTaxIfDifferentProvinceOfStoreCountry()).isFalse();
		assertThat(restored.getTaxBasisCalculation()).isEqualTo(configuration.getTaxBasisCalculation());
	}

	@Test
	@DisplayName("CT-I02 cliente na provincia da loja paga imposto federal e provincial")
	void customerInStoreProvincePaysFederalAndProvincialTaxes() throws Exception {
		List<TaxItem> taxes = taxService.calculateTax(summary(cartItem(persistProduct("100.00", defaultTaxClass), 1)),
				customerIn(quebec), store, english);

		assertThat(taxes).extracting(TaxItem::getLabel).containsExactlyInAnyOrder("GST", "QST");
		assertThat(sum(taxes)).isEqualByComparingTo("15.00");
	}

	@Test
	@DisplayName("CT-I03 cliente em outra provincia paga somente imposto nacional")
	void customerInOtherProvincePaysOnlyCountryWideTax() throws Exception {
		List<TaxItem> taxes = taxService.calculateTax(summary(cartItem(persistProduct("100.00", defaultTaxClass), 1)),
				customerIn(ontario), store, english);

		assertThat(taxes).extracting(TaxItem::getLabel).containsExactly("GST");
		assertThat(sum(taxes)).isEqualByComparingTo("5.00");
	}

	@Test
	@Tag("defeito")
	@DisplayName("CT-I04 cliente em outra provincia isento quando a loja desativa cobranca")
	void customerInOtherProvinceIsExemptWhenStoreDisablesCollection() throws Exception {
		TaxConfiguration configuration = new TaxConfiguration();
		configuration.setCollectTaxIfDifferentProvinceOfStoreCountry(false);
		taxService.saveTaxConfiguration(configuration, store);

		List<TaxItem> taxes = taxService.calculateTax(summary(cartItem(persistProduct("100.00", defaultTaxClass), 1)),
				customerIn(ontario), store, english);

		assertThat(taxes).isNull();
	}

	@Test
	@DisplayName("CT-I05 total do pedido combina itens, frete e impostos")
	void orderTotalCombinesItemsShippingAndTaxes() throws Exception {
		Product product = persistProduct("40.00", defaultTaxClass);
		OrderSummary summary = summary(cartItem(product, 2));
		ShippingSummary shipping = new ShippingSummary();
		shipping.setShipping(new BigDecimal("20.00"));
		summary.setShippingSummary(shipping);

		OrderTotalSummary result = orderService.caculateOrderTotal(summary, customerIn(quebec), store, english);

		assertThat(result.getSubTotal()).isEqualByComparingTo("80.00");
		assertThat(result.getTaxTotal()).isEqualByComparingTo("15.00");
		assertThat(result.getTotal()).isEqualByComparingTo("115.00");
	}

	@Test
	@DisplayName("CT-I06 cupom em branco nao altera o total")
	void orderTotalWithBlankCouponHasNoDiscount() throws Exception {
		OrderSummary summary = summary(cartItem(persistProduct("10.00", defaultTaxClass), 3));
		summary.setPromoCode(" ");

		OrderTotalSummary result = orderService.caculateOrderTotal(summary, customerIn(ontario), store, english);

		assertThat(result.getSubTotal()).isEqualByComparingTo("30.00");
		assertThat(result.getTotal()).isEqualByComparingTo("31.50");
	}

	@Test
	@Tag("defeito")
	@DisplayName("CT-I07 busca de aliquotas respeita a classe fiscal do produto")
	void rateLookupIsFilteredByTaxClass() throws Exception {
		TaxClass exempt = new TaxClass("EX" + UUID.randomUUID().toString().substring(0, 6));
		exempt.setMerchantStore(store);
		taxClassService.create(exempt);

		List<TaxRate> rates = taxRateService.listByCountryZoneAndTaxClass(canada, quebec, exempt, store, english);

		assertThat(rates).isEmpty();
	}

	@Test
	@Tag("defeito")
	@DisplayName("CT-I08 cupom valido reduz o subtotal do pedido")
	void validCouponReducesOrderTotal() throws Exception {
		OrderSummary summary = summary(cartItem(persistProduct("100.00", defaultTaxClass), 1));
		summary.setPromoCode("Test1234");

		OrderTotalSummary result = orderService.caculateOrderTotal(summary, customerIn(ontario), store, english);

		assertThat(result.getSubTotal()).isEqualByComparingTo("90.00");
	}

	private void persistRate(String code, String percentage, Zone zone, boolean piggyback, TaxClass taxClass)
			throws Exception {
		TaxRate rate = new TaxRate();
		rate.setCode(code);
		rate.setTaxRate(new BigDecimal(percentage));
		rate.setPiggyback(piggyback);
		rate.setCountry(canada);
		rate.setZone(zone);
		rate.setTaxClass(taxClass);
		rate.setMerchantStore(store);
		TaxRateDescription description = new TaxRateDescription();
		description.setName(code);
		description.setLanguage(english);
		description.setTaxRate(rate);
		rate.setDescriptions(new ArrayList<>(Arrays.asList(description)));
		taxRateService.create(rate);
	}

	private Product persistProduct(String price, TaxClass taxClass) throws Exception {
		Product product = new Product();
		product.setSku("CHK-" + UUID.randomUUID().toString().substring(0, 8));
		product.setType(productTypeService.getProductType(ProductType.GENERAL_TYPE));
		product.setMerchantStore(store);
		product.setTaxClass(taxClass);
		product.setAvailable(true);

		ProductDescription description = new ProductDescription();
		description.setName(product.getSku());
		description.setLanguage(english);
		description.setProduct(product);
		product.getDescriptions().add(description);

		ProductAvailability availability = new ProductAvailability();
		availability.setProductDateAvailable(new Date());
		availability.setProductQuantity(100);
		availability.setRegion("*");
		availability.setProduct(product);

		ProductPrice productPrice = new ProductPrice();
		productPrice.setDefaultPrice(true);
		productPrice.setProductPriceAmount(new BigDecimal(price));
		productPrice.setProductAvailability(availability);
		ProductPriceDescription priceDescription = new ProductPriceDescription();
		priceDescription.setName("Base price");
		priceDescription.setProductPrice(productPrice);
		priceDescription.setLanguage(english);
		productPrice.getDescriptions().add(priceDescription);
		availability.getPrices().add(productPrice);
		product.getAvailabilities().add(availability);

		productService.saveProduct(product);
		return product;
	}

	private ShoppingCartItem cartItem(Product product, int quantity) throws Exception {
		ShoppingCartItem item = new ShoppingCartItem(product);
		item.setSku(product.getSku());
		item.setItemPrice(pricingService.calculateProductPrice(product).getFinalPrice());
		item.setQuantity(quantity);
		return item;
	}

	private OrderSummary summary(ShoppingCartItem... items) {
		OrderSummary summary = new OrderSummary();
		summary.setOrderSummaryType(OrderSummaryType.ORDERTOTAL);
		summary.setProducts(new ArrayList<>(Arrays.asList(items)));
		return summary;
	}

	private Customer customerIn(Zone zone) {
		Billing billing = new Billing();
		billing.setCountry(canada);
		billing.setZone(zone);
		Customer customer = new Customer();
		customer.setBilling(billing);
		return customer;
	}

	private BigDecimal sum(List<TaxItem> taxes) {
		return taxes.stream().map(TaxItem::getItemPrice).reduce(BigDecimal.ZERO, BigDecimal::add);
	}
}
