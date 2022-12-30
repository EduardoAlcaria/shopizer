package com.salesmanager.test.checkout.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import com.fasterxml.jackson.databind.ObjectMapper;

import com.salesmanager.core.business.services.system.MerchantConfigurationService;
import com.salesmanager.core.business.services.tax.TaxClassService;
import com.salesmanager.core.business.services.tax.TaxRateService;
import com.salesmanager.core.business.services.tax.TaxServiceImpl;
import com.salesmanager.core.model.catalog.product.Product;
import com.salesmanager.core.model.common.Billing;
import com.salesmanager.core.model.common.Delivery;
import com.salesmanager.core.model.customer.Customer;
import com.salesmanager.core.model.merchant.MerchantStore;
import com.salesmanager.core.model.order.OrderSummary;
import com.salesmanager.core.model.order.OrderSummaryType;
import com.salesmanager.core.model.reference.country.Country;
import com.salesmanager.core.model.reference.language.Language;
import com.salesmanager.core.model.reference.zone.Zone;
import com.salesmanager.core.model.shipping.ShippingSummary;
import com.salesmanager.core.model.shoppingcart.ShoppingCartItem;
import com.salesmanager.core.model.system.MerchantConfiguration;
import com.salesmanager.core.model.tax.TaxBasisCalculation;
import com.salesmanager.core.model.tax.TaxConfiguration;
import com.salesmanager.core.model.tax.TaxItem;
import com.salesmanager.core.model.tax.taxclass.TaxClass;
import com.salesmanager.core.model.tax.taxrate.TaxRate;
import com.salesmanager.core.model.tax.taxrate.TaxRateDescription;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TaxServiceCalculationTest {

	private static final String TAX_CONFIGURATION_KEY = "TAX_CONFIG";

	@Mock
	private MerchantConfigurationService merchantConfigurationService;

	@Mock
	private TaxRateService taxRateService;

	@Mock
	private TaxClassService taxClassService;

	@InjectMocks
	private TaxServiceImpl taxService;

	private final Language language = new Language("en");
	private final Country brazil = country(1, "BR");
	private final Zone rioGrandeDoSul = zone(10L, "RS");
	private final Zone saoPaulo = zone(20L, "SP");
	private final TaxClass defaultTaxClass = taxClass(1L, TaxClass.DEFAULT_TAX_CLASS);
	private final TaxClass booksTaxClass = taxClass(2L, "BOOKS");

	private MerchantStore store;

	@BeforeEach
	void setUp() throws Exception {
		store = new MerchantStore();
		store.setCountry(brazil);
		store.setZone(rioGrandeDoSul);
		lenient().when(taxClassService.getByCode(anyString())).thenReturn(defaultTaxClass);
		lenient().when(merchantConfigurationService.getMerchantConfiguration(eq(TAX_CONFIGURATION_KEY), any()))
				.thenReturn(null);
	}

	@Test
	@DisplayName("CT-U01 cliente nulo nao gera imposto")
	void anonymousCustomerProducesNoTax() throws Exception {
		List<TaxItem> taxes = taxService.calculateTax(summary(item("100.00", 1, defaultTaxClass)), null, store, language);

		assertThat(taxes).isNull();
	}

	@Test
	@DisplayName("CT-U02 endereco sem zona e sem estado nao gera imposto")
	void addressWithoutZoneAndStateProducesNoTax() throws Exception {
		Customer customer = customerBilledAt(null, null);

		List<TaxItem> taxes = taxService.calculateTax(summary(item("100.00", 1, defaultTaxClass)), customer, store, language);

		assertThat(taxes).isNull();
	}

	@Test
	@DisplayName("CT-U03 aliquota unica aplicada sobre preco vezes quantidade")
	void singleRateAppliedOnPriceTimesQuantity() throws Exception {
		rates(rate("ICMS", "10", false));

		List<TaxItem> taxes = taxService.calculateTax(summary(item("100.00", 2, defaultTaxClass)),
				customerBilledAt(rioGrandeDoSul, null), store, language);

		assertThat(taxes).hasSize(1);
		assertThat(taxes.get(0).getItemPrice()).isEqualByComparingTo("20.00");
	}

	@Test
	@DisplayName("CT-U04 frete e manuseio entram na base de calculo da classe padrao")
	void shippingAndHandlingAreTaxedWithDefaultClass() throws Exception {
		rates(rate("ICMS", "10", false));
		OrderSummary summary = summary(item("100.00", 2, defaultTaxClass));
		summary.setShippingSummary(shipping("10.00", "5.00"));

		List<TaxItem> taxes = taxService.calculateTax(summary, customerBilledAt(rioGrandeDoSul, null), store, language);

		assertThat(taxes.get(0).getItemPrice()).isEqualByComparingTo("21.50");
	}

	@Test
	@DisplayName("CT-U05 manuseio sem frete nao entra na base de calculo")
	void handlingWithoutShippingIsNotTaxed() throws Exception {
		rates(rate("ICMS", "10", false));
		OrderSummary summary = summary(item("100.00", 1, defaultTaxClass));
		summary.setShippingSummary(shipping("0", "5.00"));

		List<TaxItem> taxes = taxService.calculateTax(summary, customerBilledAt(rioGrandeDoSul, null), store, language);

		assertThat(taxes.get(0).getItemPrice()).isEqualByComparingTo("10.00");
	}

	@Test
	@DisplayName("CT-U06 aliquotas combinadas incidem sobre o mesmo valor base")
	void combinedRatesUseSameBase() throws Exception {
		rates(rate("GST", "5", false), rate("PST", "8", false));

		List<TaxItem> taxes = taxService.calculateTax(summary(item("100.00", 1, defaultTaxClass)),
				customerBilledAt(rioGrandeDoSul, null), store, language);

		assertThat(taxes).extracting(TaxItem::getLabel).containsExactly("GST", "PST");
		assertThat(taxes.get(0).getItemPrice()).isEqualByComparingTo("5.00");
		assertThat(taxes.get(1).getItemPrice()).isEqualByComparingTo("8.00");
	}

	@Test
	@DisplayName("CT-U07 aliquota composta (piggyback) incide sobre valor ja tributado")
	void compoundRateUsesTaxedBase() throws Exception {
		rates(rate("GST", "5", false), rate("PST", "8", true));

		List<TaxItem> taxes = taxService.calculateTax(summary(item("100.00", 1, defaultTaxClass)),
				customerBilledAt(rioGrandeDoSul, null), store, language);

		assertThat(taxes.get(0).getItemPrice()).isEqualByComparingTo("5.00");
		assertThat(taxes.get(1).getItemPrice()).isEqualByComparingTo("8.40");
	}

	@Test
	@DisplayName("CT-U08 valor limite de arredondamento HALF_UP em centavos")
	void roundsHalfUpToCents() throws Exception {
		rates(rate("ICMS", "10", false));

		List<TaxItem> taxes = taxService.calculateTax(summary(item("0.25", 1, defaultTaxClass)),
				customerBilledAt(rioGrandeDoSul, null), store, language);

		assertThat(taxes.get(0).getItemPrice()).isEqualByComparingTo("0.03");
	}

	@Test
	@DisplayName("CT-U09 sem aliquota cadastrada nao gera imposto")
	void noRatesProducesNoTax() throws Exception {
		rates();

		List<TaxItem> taxes = taxService.calculateTax(summary(item("100.00", 1, defaultTaxClass)),
				customerBilledAt(rioGrandeDoSul, null), store, language);

		assertThat(taxes).isNull();
	}

	@Test
	@DisplayName("CT-U10 nao cobra imposto de outro estado quando configurado")
	void doesNotCollectTaxFromOtherProvinceWhenDisabled() throws Exception {
		TaxConfiguration configuration = new TaxConfiguration();
		configuration.setCollectTaxIfDifferentProvinceOfStoreCountry(false);
		storeTaxConfiguration(configuration);
		rates(rate("ICMS", "10", false));

		List<TaxItem> taxes = taxService.calculateTax(summary(item("100.00", 1, defaultTaxClass)),
				customerBilledAt(saoPaulo, null), store, language);

		assertThat(taxes).isNull();
	}

	@Test
	@DisplayName("CT-U11 estado informado como texto usa busca por estado")
	void stateProvinceTextUsesStateLookup() throws Exception {
		when(taxRateService.listByCountryStateProvinceAndTaxClass(any(), eq("Ontario"), any(), any(), any()))
				.thenReturn(Collections.singletonList(rate("HST", "13", false)));

		List<TaxItem> taxes = taxService.calculateTax(summary(item("100.00", 1, defaultTaxClass)),
				customerBilledAt(null, "Ontario"), store, language);

		assertThat(taxes.get(0).getItemPrice()).isEqualByComparingTo("13.00");
	}

	@Test
	@Tag("defeito")
	@DisplayName("CT-U12 base SHIPPINGADDRESS deve usar o endereco de entrega")
	void shippingAddressBasisUsesDeliveryAddress() throws Exception {
		TaxConfiguration configuration = new TaxConfiguration();
		configuration.setTaxBasisCalculation(TaxBasisCalculation.SHIPPINGADDRESS);
		storeTaxConfiguration(configuration);
		when(taxRateService.listByCountryZoneAndTaxClass(any(), eq(saoPaulo), any(), any(), any()))
				.thenReturn(Collections.singletonList(rate("ICMS-SP", "18", false)));
		when(taxRateService.listByCountryZoneAndTaxClass(any(), eq(rioGrandeDoSul), any(), any(), any()))
				.thenReturn(Collections.singletonList(rate("ICMS-RS", "17", false)));
		Customer customer = customerBilledAt(rioGrandeDoSul, null);
		Delivery delivery = new Delivery();
		delivery.setCountry(brazil);
		delivery.setZone(saoPaulo);
		customer.setDelivery(delivery);

		List<TaxItem> taxes = taxService.calculateTax(summary(item("100.00", 1, defaultTaxClass)), customer, store, language);

		assertThat(taxes).extracting(TaxItem::getLabel).containsExactly("ICMS-SP");
	}

	@Test
	@Tag("defeito")
	@DisplayName("CT-U13 base STOREADDRESS deve usar o endereco da loja")
	void storeAddressBasisUsesStoreAddress() throws Exception {
		TaxConfiguration configuration = new TaxConfiguration();
		configuration.setTaxBasisCalculation(TaxBasisCalculation.STOREADDRESS);
		storeTaxConfiguration(configuration);
		rates(rate("ICMS", "10", false));

		List<TaxItem> taxes = taxService.calculateTax(summary(item("100.00", 1, defaultTaxClass)),
				customerBilledAt(null, null), store, language);

		assertThat(taxes).isNotNull();
		assertThat(taxes.get(0).getItemPrice()).isEqualByComparingTo("10.00");
	}

	@Test
	@Tag("defeito")
	@DisplayName("CT-U14 imposto de mesmo codigo em classes diferentes deve ser somado")
	void sameTaxCodeAcrossClassesIsConsolidated() throws Exception {
		rates(rate("ICMS", "10", false));

		List<TaxItem> taxes = taxService.calculateTax(
				summary(item("100.00", 1, defaultTaxClass), item("50.00", 1, booksTaxClass)),
				customerBilledAt(rioGrandeDoSul, null), store, language);

		assertThat(taxes).hasSize(1);
		assertThat(taxes.get(0).getItemPrice()).isEqualByComparingTo("15.00");
	}

	@Test
	@Tag("defeito")
	@DisplayName("CT-U34 serializacao da configuracao preserva as regras de cobranca")
	void configurationJsonKeepsCollectionFlags() throws Exception {
		TaxConfiguration configuration = new TaxConfiguration();
		configuration.setCollectTaxIfDifferentProvinceOfStoreCountry(false);
		configuration.setCollectTaxIfDifferentCountryOfStoreCountry(true);

		TaxConfiguration restored = new ObjectMapper().readValue(configuration.toJSONString(), TaxConfiguration.class);

		assertThat(restored.isCollectTaxIfDifferentProvinceOfStoreCountry()).isFalse();
		assertThat(restored.isCollectTaxIfDifferentCountryOfStoreCountry()).isTrue();
	}

	private void storeTaxConfiguration(TaxConfiguration configuration) throws Exception {
		MerchantConfiguration merchantConfiguration = new MerchantConfiguration();
		merchantConfiguration.setValue(new ObjectMapper().writeValueAsString(configuration));
		when(merchantConfigurationService.getMerchantConfiguration(eq(TAX_CONFIGURATION_KEY), any()))
				.thenReturn(merchantConfiguration);
	}

	private void rates(TaxRate... rates) throws Exception {
		when(taxRateService.listByCountryZoneAndTaxClass(any(), any(), any(), any(), any()))
				.thenReturn(new ArrayList<>(Arrays.asList(rates)));
	}

	private Customer customerBilledAt(Zone zone, String state) {
		Billing billing = new Billing();
		billing.setCountry(brazil);
		billing.setZone(zone);
		billing.setState(state);
		Customer customer = new Customer();
		customer.setBilling(billing);
		return customer;
	}

	private OrderSummary summary(ShoppingCartItem... items) {
		OrderSummary summary = new OrderSummary();
		summary.setOrderSummaryType(OrderSummaryType.ORDERTOTAL);
		summary.setProducts(new ArrayList<>(Arrays.asList(items)));
		return summary;
	}

	private ShippingSummary shipping(String shipping, String handling) {
		ShippingSummary shippingSummary = new ShippingSummary();
		shippingSummary.setShipping(new BigDecimal(shipping));
		shippingSummary.setHandling(new BigDecimal(handling));
		return shippingSummary;
	}

	private ShoppingCartItem item(String price, int quantity, TaxClass taxClass) {
		Product product = new Product();
		product.setTaxClass(taxClass);
		ShoppingCartItem item = new ShoppingCartItem(product);
		item.setItemPrice(new BigDecimal(price));
		item.setQuantity(quantity);
		return item;
	}

	private TaxRate rate(String code, String percentage, boolean piggyback) {
		TaxRateDescription description = new TaxRateDescription();
		description.setName(code);
		TaxRate rate = new TaxRate();
		rate.setCode(code);
		rate.setTaxRate(new BigDecimal(percentage));
		rate.setPiggyback(piggyback);
		rate.setDescriptions(Collections.singletonList(description));
		return rate;
	}

	private static TaxClass taxClass(Long id, String code) {
		TaxClass taxClass = new TaxClass(code);
		taxClass.setId(id);
		return taxClass;
	}

	private static Country country(Integer id, String isoCode) {
		Country country = new Country(isoCode);
		country.setId(id);
		return country;
	}

	private static Zone zone(Long id, String code) {
		Zone zone = new Zone();
		zone.setId(id);
		zone.setCode(code);
		zone.setName(code);
		return zone;
	}
}
