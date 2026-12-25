package io.github.sspanak.tt9.languages;

/**
 * Hebrew "sofit" (final-form) letter helpers.
 *
 * Five Hebrew letters have distinct final-form glyphs used only at word end:
 *   מ → ם (mem sofit)
 *   נ → ן (nun sofit)
 *   צ → ץ (tsade sofit)
 *   פ → ף (peh sofit)
 *   כ → ך (kaf sofit)
 *
 * On a physical Hebrew keyboard both variants are typed directly. On a touch keyboard using
 * SI-1452, three sofit forms sit on their own keys (ם ן ך) but the other two (ף ץ) are
 * accessed via long-press. Users don't reliably reach for those, so the Hebrew IME
 * convention is to auto-convert at word-boundary: whatever regular form the user typed at the
 * end of a word gets replaced with the sofit variant when the word commits. Hebrew orthography
 * makes this unambiguous — a word-final ם/ן/ץ/ף/ך MUST be sofit; there is no case where the
 * regular form is orthographically correct at word end.
 *
 * Also used the opposite way (normalizeToRegular) so prefix lookup treats "שלומ" (typed by
 * the user before commit) and "שלום" (in the dictionary) as equivalent.
 */
public class HebrewSofit {
	private HebrewSofit() {}

	/**
	 * True when [language] uses the Hebrew alphabet (Hebrew or Yiddish). Yiddish shares the
	 * alphabet including sofit forms — same normalization rules apply.
	 */
	public static boolean appliesTo(Language language) {
		if (language == null) return false;
		String code = language.getLocale().getLanguage();
		return "iw".equals(code) || "he".equals(code) || "ji".equals(code) || "yi".equals(code);
	}

	/**
	 * If [word]'s last character is a Hebrew regular form with a sofit variant, return the word
	 * with that character replaced by its sofit. Otherwise return [word] unchanged. Yiddish uses
	 * the same alphabet — the caller decides whether to invoke us based on language.
	 */
	public static String applyFinalForm(String word) {
		if (word == null || word.isEmpty()) return word;
		char last = word.charAt(word.length() - 1);
		char converted;
		switch (last) {
			case 'מ': converted = 'ם'; break;
			case 'נ': converted = 'ן'; break;
			case 'צ': converted = 'ץ'; break;
			case 'פ': converted = 'ף'; break;
			case 'כ': converted = 'ך'; break;
			default: return word;
		}
		return word.substring(0, word.length() - 1) + converted;
	}

	/**
	 * Text for a whole-suggestion commit. In predictive (word) mode the suggestion is a complete
	 * word, so its last letter gets the final form. In letter-by-letter (ABC) mode the suggestion
	 * is a single letter that is usually in the middle of a word, so it is committed exactly as
	 * typed; the final form is applied later, at the word boundary
	 * (see {@link #adjustBeforeCommit} and {@link #finalFormAtCursor}).
	 */
	public static String forWholeSuggestionCommit(String suggestion, boolean letterByLetter) {
		return letterByLetter ? suggestion : applyFinalForm(suggestion);
	}


	/**
	 * Letter-by-letter (ABC) mode: decides what to do with the last character of the text already
	 * in the field ([before]) when [next] is committed right after it.
	 *
	 * - [next] is a word boundary (space, punctuation, new line) and [before] ends with a regular
	 *   מ/נ/צ/פ/כ that closes a word of at least two letters: returns its final form, so "שלומ" + " "
	 *   becomes "שלום ".
	 * - [next] starts with a Hebrew letter and [before] ends with a final form: returns the
	 *   regular letter, because a final form never sits inside a word. "שלום" + "י" becomes "שלומי".
	 *
	 * Returns 0 when nothing should change.
	 */
	public static char adjustBeforeCommit(CharSequence before, CharSequence next) {
		if (before == null || before.length() == 0 || next == null || next.length() == 0) return 0;
		if (isWordBoundary(next.charAt(0))) return finalFormAtWordEnd(before);
		if (isHebrewLetter(next.charAt(0))) return toRegular(before.charAt(before.length() - 1));
		return 0;
	}


	/**
	 * Letter-by-letter (ABC) mode, applied right after [committed] went into the field.
	 * [textBeforeCursor] is the text before the cursor, ending with [committed]. Returns the new
	 * text for the last (committed.length() + 1) characters before the cursor, or null when
	 * nothing changes (see {@link #adjustBeforeCommit}).
	 */
	public static String rewriteAfterCommit(String textBeforeCursor, String committed) {
		if (textBeforeCursor == null || committed == null || committed.isEmpty()) return null;
		if (textBeforeCursor.length() <= committed.length() || !textBeforeCursor.endsWith(committed)) return null;

		final String preceding = textBeforeCursor.substring(0, textBeforeCursor.length() - committed.length());
		final char replacement = adjustBeforeCommit(preceding, committed);
		return replacement == 0 ? null : replacement + committed;
	}


	/**
	 * Letter-by-letter (ABC) mode: the word before the cursor is finished without a boundary
	 * character being typed (Enter / editor action, leaving the field). Returns the final form for
	 * the last character of [before] when it closes a word, or 0. Nothing changes when the cursor
	 * is inside a word, i.e. [after] continues with a letter.
	 */
	public static char finalFormAtCursor(CharSequence before, CharSequence after) {
		if (after != null && after.length() > 0 && !isWordBoundary(after.charAt(0))) return 0;
		return finalFormAtWordEnd(before);
	}


	/**
	 * A regular מ/נ/צ/פ/כ at the end of [before] that closes a word of two or more letters, as its
	 * final form; otherwise 0. A lone letter ("כ" in a list, "מ" before a dash) is left alone, and
	 * so is a letter carrying a diacritic (Yiddish פֿ, pointed letters), as applyFinalForm does.
	 */
	private static char finalFormAtWordEnd(CharSequence before) {
		if (before == null || before.length() < 2) return 0;
		final char finalForm = toFinal(before.charAt(before.length() - 1));
		if (finalForm == 0) return 0;

		// the previous letter may carry points (e.g. "שָׁלוֹמ"), skip them
		for (int i = before.length() - 2; i >= 0; i--) {
			final char c = before.charAt(i);
			if (isMark(c)) continue;
			return isHebrewLetter(c) ? finalForm : 0;
		}

		return 0;
	}


	/**
	 * Characters that end a word: white space and punctuation. Geresh and gershayim (and the ASCII
	 * ' and " typed in their place) are not boundaries, because the letter before them stays
	 * regular in abbreviations: פרופ' , מנכ"ל.
	 */
	public static boolean isWordBoundary(char c) {
		if (Character.isWhitespace(c)) return true;
		if (Character.isLetterOrDigit(c) || isMark(c)) return false;
		return c != '\'' && c != '"' && c != '\u05F3' && c != '\u05F4' && c != '\u2019' && c != '`';
	}


	/** Hebrew letters, including the Yiddish ligatures װ ױ ײ and the precomposed forms (פֿ, אַ, …). */
	public static boolean isHebrewLetter(char c) {
		return (c >= '\u05D0' && c <= '\u05EA') || (c >= '\u05F0' && c <= '\u05F2') || (c >= '\uFB1D' && c <= '\uFB4F' && c != '\uFB29');
	}


	private static boolean isMark(char c) {
		return Character.getType(c) == Character.NON_SPACING_MARK;
	}


	private static char toFinal(char c) {
		switch (c) {
			case 'מ': return 'ם';
			case 'נ': return 'ן';
			case 'צ': return 'ץ';
			case 'פ': return 'ף';
			case 'כ': return 'ך';
			default: return 0;
		}
	}


	private static char toRegular(char c) {
		switch (c) {
			case 'ם': return 'מ';
			case 'ן': return 'נ';
			case 'ץ': return 'צ';
			case 'ף': return 'פ';
			case 'ך': return 'כ';
			default: return 0;
		}
	}


	/**
	 * Normalize every sofit form in [s] to its regular counterpart. Used at prefix-lookup time
	 * so a stem typed with regular letters ("שלומ") matches a dictionary entry with a sofit
	 * ("שלום"). Fast path: returns the input reference when nothing needs converting.
	 */
	public static String normalizeToRegular(String s) {
		if (s == null || s.isEmpty()) return s;
		int i;
		for (i = 0; i < s.length(); i++) {
			char c = s.charAt(i);
			if (c == 'ם' || c == 'ן' || c == 'ץ' || c == 'ף' || c == 'ך') break;
		}
		if (i == s.length()) return s;
		StringBuilder sb = new StringBuilder(s.length());
		sb.append(s, 0, i);
		for (int j = i; j < s.length(); j++) {
			char c = s.charAt(j);
			switch (c) {
				case 'ם': sb.append('מ'); break;
				case 'ן': sb.append('נ'); break;
				case 'ץ': sb.append('צ'); break;
				case 'ף': sb.append('פ'); break;
				case 'ך': sb.append('כ'); break;
				default: sb.append(c); break;
			}
		}
		return sb.toString();
	}
}
