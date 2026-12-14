package org.javlo.navigation;

import org.javlo.helper.StringHelper;

/**
 * create url based on the title of the page and the section, all non ascii
 * chars are converted to there ascii equivalent (é,è -> e, à -> a, œ -> oe...).
 *
 * @author Patrick Vandermaesen
 *
 */
public class TitleAndSectionURLCreatorASCII extends TitleAndSectionURLCreator {

	private static final String[][] SPECIAL_REPLACEMENTS = new String[][] { { " ", " " }, { "æ", "ae" }, { "Æ", "AE" }, { "Œ", "OE" }, { "ß", "ss" }, { "ø", "o" }, { "Ø", "O" }, { "đ", "d" }, { "Đ", "D" }, { "ł", "l" }, { "Ł", "L" }, { "ð", "d" }, { "Ð", "D" }, { "þ", "th" }, { "Þ", "TH" }, { "‘", "'" }, { "“", "\"" }, { "”", "\"" }, { "–", "-" }, { "—", "-" } };

	public static String toASCII(String text) {
		if (text == null) {
			return null;
		}
		for (String[] r : SPECIAL_REPLACEMENTS) {
			text = text.replace(r[0], r[1]);
		}
		return StringHelper.removeAccents(text);
	}

	@Override
	protected String cleanString(String text) {
		return toASCII(super.cleanString(text));
	}

	public static void main(String[] args) {
		System.out.println(StringHelper.createI18NURL(toASCII("Nos stages pour enfants de 2,5 à 16 ans")));
		System.out.println(StringHelper.createI18NURL(toASCII("Activités d'été & cœur")));
	}

}
