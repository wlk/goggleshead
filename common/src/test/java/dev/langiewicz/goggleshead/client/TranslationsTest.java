package dev.langiewicz.goggleshead.client;

import static java.util.function.Predicate.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.langiewicz.goggleshead.core.TrackingStatus;
import eu.midnightdust.lib.config.MidnightConfig;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.lang.reflect.Field;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Minecraft shows {@code <language>.json} when the game uses that language and falls back to
 * English per key, so every translation must cover exactly the English keys. New language files in
 * {@code assets/goggleshead/lang/} are picked up automatically.
 */
class TranslationsTest {

	private static final String ENGLISH = "en_us";
	private static final String LANG_DIR = "/assets/" + GogglesHead.MOD_ID + "/lang/";
	private static final String CONFIG_PREFIX = GogglesHead.MOD_ID + ".midnightconfig.";
	private static final Pattern PLACEHOLDER = Pattern.compile("%(\\d+\\$)?[sd]");
	private static final String JSON = ".json";

	@Test
	void polishIsShipped() {
		assertTrue(translations().contains("pl_pl"), "translations found: " + translations());
	}

	@ParameterizedTest
	@MethodSource("translations")
	void translationHasExactlyTheEnglishKeys(String language) {
		assertEquals(load(ENGLISH).keySet(), load(language).keySet());
	}

	@ParameterizedTest
	@MethodSource("translations")
	void translationKeepsEveryPlaceholder(String language) {
		Map<String, String> translated = load(language);

		load(ENGLISH).forEach((key, text) ->
				assertEquals(placeholders(text), placeholders(translated.getOrDefault(key, "")), key));
	}

	@ParameterizedTest
	@MethodSource("languages")
	void noTextIsBlank(String language) {
		load(language).forEach((key, text) -> assertFalse(text.isBlank(), key));
	}

	@Test
	void everySettingCategoryAndChoiceHasEnglishText() {
		Map<String, String> english = load(ENGLISH);

		List<String> missing = settingsScreenKeys().filter(not(english::containsKey)).toList();

		assertEquals(List.of(), missing);
	}

	@Test
	void everyStatusMessageHasEnglishText() {
		Map<String, String> english = load(ENGLISH);

		List<String> missing = Arrays.stream(TrackingStatus.values())
				.map(GogglesHead::statusKey)
				.filter(not(english::containsKey))
				.toList();

		assertEquals(List.of(), missing);
	}

	@Test
	void modListDescriptionIsTranslatableOnBothLoaders() {
		Map<String, String> english = load(ENGLISH);

		assertNotNull(english.get("modmenu.descriptionTranslation." + GogglesHead.MOD_ID));
		assertNotNull(english.get("neoforge.screen.mods.info.description." + GogglesHead.MOD_ID));
	}

	static List<String> languages() {
		Path dir = langDir();
		try (Stream<Path> files = Files.list(dir)) {
			return files.map(file -> file.getFileName().toString())
					.filter(name -> name.endsWith(JSON))
					.map(name -> name.substring(0, name.length() - JSON.length()))
					.sorted()
					.toList();
		} catch (IOException e) {
			throw new IllegalStateException("cannot list " + dir, e);
		}
	}

	/** The language folder on the test classpath (the processed main resources). */
	private static Path langDir() {
		URL url = TranslationsTest.class.getResource(LANG_DIR);
		assertNotNull(url, "missing " + LANG_DIR);
		try {
			return Path.of(url.toURI());
		} catch (URISyntaxException e) {
			throw new IllegalStateException("unexpected resource URL " + url, e);
		}
	}

	static List<String> translations() {
		return languages().stream().filter(not(ENGLISH::equals)).toList();
	}

	private static Stream<String> settingsScreenKeys() {
		List<Field> entries = Arrays.stream(GogglesHeadConfig.class.getFields())
				.filter(field -> field.isAnnotationPresent(MidnightConfig.Entry.class))
				.toList();
		Stream<String> labels = entries.stream().map(field -> CONFIG_PREFIX + field.getName());
		Stream<String> categories = entries.stream()
				.map(field -> CONFIG_PREFIX + "category." + field.getAnnotation(MidnightConfig.Entry.class).category())
				.distinct();
		Stream<String> choices = entries.stream()
				.map(Field::getType)
				.filter(Class::isEnum)
				.distinct()
				.flatMap(TranslationsTest::choiceKeys);
		return Stream.of(Stream.of(CONFIG_PREFIX + "title"), labels, categories, choices).flatMap(keys -> keys);
	}

	private static Stream<String> choiceKeys(Class<?> enumType) {
		String prefix = CONFIG_PREFIX + "enum." + enumType.getSimpleName() + ".";
		return Arrays.stream(enumType.getEnumConstants()).map(constant -> prefix + ((Enum<?>) constant).name());
	}

	private static List<String> placeholders(String text) {
		Matcher matcher = PLACEHOLDER.matcher(text);
		return matcher.results().map(match -> match.group()).sorted().toList();
	}

	private static Map<String, String> load(String language) {
		String path = LANG_DIR + language + ".json";
		try (InputStream in = TranslationsTest.class.getResourceAsStream(path)) {
			assertNotNull(in, "missing " + path);
			try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
				JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
				return json.entrySet().stream()
						.collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, entry -> text(entry.getValue())));
			}
		} catch (IOException e) {
			throw new IllegalStateException("cannot read " + path, e);
		}
	}

	private static String text(JsonElement value) {
		return value.getAsString();
	}
}
