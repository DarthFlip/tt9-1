package io.github.sspanak.tt9.languages;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Final-form (sofit) handling for Hebrew and Yiddish, portal task #384.
 *
 * ABC (letter-by-letter) mode commits every letter on its own. The helpers below replay those
 * commits the way SuggestionOps.adjustSofitAfterCommit / applySofitAtCursor do, against a plain
 * string standing in for the text field.
 */
public class HebrewSofitTest {

	/** Commits each piece in turn, as ABC mode does, and returns the field text. */
	private static String abc(String... commits) {
		String field = "";
		for (String piece : commits) {
			field += piece;
			final String rewritten = HebrewSofit.rewriteAfterCommit(field, piece);
			if (rewritten != null) {
				field = field.substring(0, field.length() - rewritten.length()) + rewritten;
			}
		}
		return field;
	}

	/** One commit per character of [word]. */
	private static String[] letters(String word) {
		String[] out = new String[word.length()];
		for (int i = 0; i < word.length(); i++) out[i] = String.valueOf(word.charAt(i));
		return out;
	}

	private static String abcWord(String word, String... more) {
		String[] l = letters(word);
		String[] all = new String[l.length + more.length];
		System.arraycopy(l, 0, all, 0, l.length);
		System.arraycopy(more, 0, all, l.length, more.length);
		return abc(all);
	}

	/** Enter / editor action / leaving the field with the cursor between [before] and [after]. */
	private static String finishAt(String before, String after) {
		final char c = HebrewSofit.finalFormAtCursor(before, after);
		return (c == 0 ? before : before.substring(0, before.length() - 1) + c) + after;
	}


	// ---------- ABC mode, Hebrew: letters in the middle of a word stay regular ----------

	@Test
	public void abcHebrewReportedCase() {
		// ticket 9525: מ then צ used to give "םץ"
		assertEquals("מצ", abc("מ", "צ"));
		assertEquals("מ", abc("מ"));
	}

	@Test
	public void abcHebrewMidWordLettersStayRegular() {
		assertEquals("שלומי", abcWord("שלומי"));
		assertEquals("מצנפכה", abcWord("מצנפכה"));
		assertEquals("ממשלה", abcWord("ממשלה"));
		assertEquals("כנפיים", abcWord("כנפיים"));
	}

	@Test
	public void abcHebrewWholeSuggestionCommitIsUnchanged() {
		// the per-letter commit itself must not convert (the old bug)
		for (String l : new String[] {"מ", "נ", "צ", "פ", "כ"}) {
			assertEquals(l, HebrewSofit.forWholeSuggestionCommit(l, true));
		}
		assertEquals("שלומ", HebrewSofit.forWholeSuggestionCommit("שלומ", true));
	}


	// ---------- ABC mode, Hebrew: word end ----------

	@Test
	public void abcHebrewSpace() {
		assertEquals("שלום ", abcWord("שלומ", " "));
		assertEquals("עם ", abcWord("עמ", " "));
		assertEquals("בן ", abcWord("בנ", " "));
		assertEquals("ארץ ", abcWord("ארצ", " "));
		assertEquals("כף ", abcWord("כפ", " "));
		assertEquals("מלך ", abcWord("מלכ", " "));
		assertEquals("שלום עולם ", abc(join(letters("שלומ"), " ", letters("עולמ"), " ")));
	}

	@Test
	public void abcHebrewPunctuation() {
		for (String p : new String[] {".", ",", "?", "!", ":", ";", "-", ")", "־"}) {
			assertEquals("punctuation " + p, "שלום" + p, abcWord("שלומ", p));
		}
	}

	@Test
	public void abcHebrewNewLineCommitted() {
		assertEquals("שלום\n", abcWord("שלומ", "\n"));
	}

	@Test
	public void abcHebrewEnterOrEditorAction() {
		assertEquals("שלום", finishAt(abcWord("שלומ"), ""));
		assertEquals("תודה רבה מלך", finishAt(abcWord("תודה רבה מלכ"), ""));
	}

	@Test
	public void abcHebrewLeavingTheField() {
		assertEquals("שלום", finishAt("שלומ", ""));
		assertEquals("שלום עולם", finishAt("שלומ", " עולם"));
		assertEquals("שלום.", finishAt("שלומ", "."));
		// cursor inside a word: nothing changes
		assertEquals("שלומי", finishAt("שלומ", "י"));
		assertEquals("", finishAt("", ""));
	}

	@Test
	public void abcHebrewOtherLettersAtWordEndUntouched() {
		assertEquals("תודה ", abcWord("תודה", " "));
		assertEquals("ספר ", abcWord("ספר", " "));
	}


	// ---------- ABC mode, Hebrew: a final form followed by a letter goes back to regular ----------

	@Test
	public void abcHebrewFinalFormRevertsWhenWordContinues() {
		assertEquals("שלומי", abc("ש", "ל", "ו", "ם", "י"));
		assertEquals("עניין", abc("ע", "ן", "י", "י", "ן"));
		assertEquals("ארצות", abc("א", "ר", "ץ", "ו", "ת"));
		assertEquals("כפית", abc("ך", "פ", "י", "ת"));
		assertEquals("מלכה", abc("מ", "ל", "ך", "ה"));
		assertEquals("יפה", abc("י", "ף", "ה"));
	}

	@Test
	public void abcHebrewSpaceThenRetypedLetter() {
		// "שלום " converted, the space deleted, then the word continued
		final String converted = abcWord("שלומ", " ");
		final String afterBackspace = converted.substring(0, converted.length() - 1);
		assertEquals("שלומי", abc(afterBackspace, "י"));
	}

	@Test
	public void abcHebrewFinalFormBeforeBoundaryStays() {
		assertEquals("שלום ", abc("ש", "ל", "ו", "ם", " "));
	}


	// ---------- ABC mode, Hebrew: cases that must not convert ----------

	@Test
	public void abcHebrewAbbreviationsKeepRegularForm() {
		assertEquals("פרופ'", abcWord("פרופ", "'"));
		assertEquals("פרופ׳", abcWord("פרופ", "׳"));
		assertEquals("מנכ\"ל", abcWord("מנכ", "\"", "ל"));
		assertEquals("מנכ״ל", abcWord("מנכ", "״", "ל"));
	}

	@Test
	public void abcHebrewSingleLetterLeftAlone() {
		assertEquals("כ, מ ", abc("כ", ",", " ", "מ", " "));
		assertEquals("א. מ", finishAt(abc("א", ".", " ", "מ"), ""));
	}

	@Test
	public void abcHebrewDigitsAreNotWordBoundaries() {
		assertEquals("שלומ1", abcWord("שלומ", "1"));
	}

	@Test
	public void abcHebrewPointedWord() {
		assertEquals("שָׁלוֹם ", abc(join(letters("שָׁלוֹמ"), " ")));
	}

	@Test
	public void abcHebrewLatinTextUntouched() {
		assertEquals("cm ", abc("c", "m", " "));
	}


	// ---------- predictive (word) mode, Hebrew ----------

	@Test
	public void predictiveHebrewWordGetsFinalForm() {
		// a whole word is committed at once: strip tap / OK / delayed accept
		assertEquals("שלום", HebrewSofit.forWholeSuggestionCommit("שלומ", false));
		assertEquals("ארץ", HebrewSofit.forWholeSuggestionCommit("ארצ", false));
		assertEquals("מלך", HebrewSofit.forWholeSuggestionCommit("מלכ", false));
		// dictionary words are already correct
		assertEquals("שלום", HebrewSofit.forWholeSuggestionCommit("שלום", false));
		assertEquals("שלומי", HebrewSofit.forWholeSuggestionCommit("שלומי", false));
	}

	@Test
	public void predictiveHebrewSpaceOrPunctuationOnComposingWord() {
		// TypingHandler.onText converts the composing stem before a space / punctuation
		assertEquals("שלום", HebrewSofit.applyFinalForm("שלומ"));
		assertEquals("תודה", HebrewSofit.applyFinalForm("תודה"));
		assertEquals("", HebrewSofit.applyFinalForm(""));
	}

	@Test
	public void predictivePrefixLookupNormalisesFinalForms() {
		assertEquals("שלומ", HebrewSofit.normalizeToRegular("שלום"));
		assertEquals("ארצ", HebrewSofit.normalizeToRegular("ארץ"));
	}


	// ---------- Yiddish ----------

	@Test
	public void abcYiddishMidWord() {
		assertEquals("מאַמע", abc(letters("מאַמע")));
		assertEquals("פֿונעם", abc(letters("פֿונעם")));
	}

	@Test
	public void abcYiddishWordEnd() {
		assertEquals("פֿון ", abc(join(letters("פֿונ"), " ")));
		// ligature + patah before the last letter: זײַן
		assertEquals("זײַן ", abc(join(letters("זײַנ"), " ")));
		assertEquals("װאַרעם.", abc(join(letters("װאַרעמ"), ".")));
		assertEquals("זײַן", finishAt(abc(letters("זײַנ")), ""));
		// precomposed פֿ (U+FB4E)
		assertEquals("פֿון ", abc("פֿ", "ו", "נ", " "));
	}

	@Test
	public void abcYiddishFinalFormReverts() {
		assertEquals("װאַרעמע", abc(join(letters("װאַרע"), "ם", "ע")));
	}

	@Test
	public void yiddishPehWithRafeIsNotConverted() {
		// פֿ ends with the rafe mark, so like applyFinalForm the word end is left as typed
		assertEquals("אױפֿ", HebrewSofit.applyFinalForm("אױפֿ"));
		assertEquals("אױפֿ ", abc(join(letters("אױפֿ"), " ")));
		assertEquals("אױפֿ", finishAt("אױפֿ", ""));
	}

	@Test
	public void predictiveYiddish() {
		assertEquals("פֿון", HebrewSofit.forWholeSuggestionCommit("פֿונ", false));
		assertEquals("זײַן", HebrewSofit.forWholeSuggestionCommit("זײַנ", false));
		assertEquals("פֿונ", HebrewSofit.forWholeSuggestionCommit("פֿונ", true));
	}


	// ---------- helpers ----------

	@Test
	public void wordBoundaries() {
		assertTrue(HebrewSofit.isWordBoundary(' '));
		assertTrue(HebrewSofit.isWordBoundary('\n'));
		assertTrue(HebrewSofit.isWordBoundary('.'));
		assertTrue(HebrewSofit.isWordBoundary('-'));
		assertTrue(HebrewSofit.isWordBoundary('־')); // maqaf
		assertFalse(HebrewSofit.isWordBoundary('\''));
		assertFalse(HebrewSofit.isWordBoundary('"'));
		assertFalse(HebrewSofit.isWordBoundary('׳'));
		assertFalse(HebrewSofit.isWordBoundary('״'));
		assertFalse(HebrewSofit.isWordBoundary('א'));
		assertFalse(HebrewSofit.isWordBoundary('ם'));
		assertFalse(HebrewSofit.isWordBoundary('5'));
		assertFalse(HebrewSofit.isWordBoundary('ֿ')); // rafe
	}

	@Test
	public void rewriteAfterCommitIgnoresMismatchedField() {
		// the field did not answer, or answered with something else
		assertNull(HebrewSofit.rewriteAfterCommit("\u001F", " "));
		assertNull(HebrewSofit.rewriteAfterCommit("", " "));
		assertNull(HebrewSofit.rewriteAfterCommit(" ", " "));
		assertNull(HebrewSofit.rewriteAfterCommit("שלומ", " "));
		assertNull(HebrewSofit.rewriteAfterCommit("שלומ ", ""));
		assertEquals("ם ", HebrewSofit.rewriteAfterCommit("שלומ ", " "));
	}


	private static String[] join(Object... parts) {
		java.util.ArrayList<String> out = new java.util.ArrayList<>();
		for (Object p : parts) {
			if (p instanceof String[]) {
				java.util.Collections.addAll(out, (String[]) p);
			} else {
				out.add((String) p);
			}
		}
		return out.toArray(new String[0]);
	}
}
