# Translation Contributions

Translations are welcome through normal GitHub pull requests. You can contribute a complete locale or just translate a few strings; partial translations are useful too.

## Translation Files

Add translated language files under:

`src/main/resources/assets/praeteritum_futurum/lang/`

Name each JSON file with the Minecraft locale code, for example `de_de.json` or `es_es.json`. Use the committed [English reference file](translations/en_us.json) for translation keys and their current English text. It is a tracked snapshot of the English entries maintained in `ModLanguageProvider.java`.

## How to Contribute

1. Create a JSON file for the language you want to translate, or update that locale's existing file.
2. Copy the keys you want to translate from the [English reference file](translations/en_us.json) and translate their values. Keep each key exactly as written.
3. Check that the JSON is valid, then open a pull request describing the locale and how much of it you translated.

For example, a locale file can contain only the strings you have translated:

```json
{
  "tooltip.praeteritum_futurum.configured": "Konfiguriert",
  "tooltip.praeteritum_futurum.filter_mode": "Modus: %s"
}
```

Missing entries use the English fallback in game, so you do not need to copy every key. Please keep formatting placeholders such as `%s` in translated values, including their number and order, and escape quotation marks or backslashes as required by JSON. Do not add comments or trailing commas to JSON files.

## Scope and Review

- Translation-only contributions should add or update locale JSON files. Do not change translation keys or edit `ModLanguageProvider.java` for another language.
- You do not need to run `runData` for a locale-only change. When English keys or values change, update `ModLanguageProvider.java` and run the data-generation task described in [CONTRIBUTING.md](../CONTRIBUTING.md#data-generation); `runData` automatically refreshes `docs/translations/en_us.json` from the generated English file. Commit the tracked snapshot, not the ignored files under `src/generated/resources/`.
- Keep recurring terms consistent within a locale, especially names such as Machine Framework, I/O Module, Redstone Module, and Anomaly Compass. If a string is unclear or lacks context, ask in the pull request or open an issue rather than guessing.
- If possible, check the translated strings in game with that language selected and ask a fluent speaker to review them.