package org.javlo.security;

import junit.framework.TestCase;

public class TokenEqualsTest extends TestCase {

	public void testEquals() {
		assertTrue(TokenEncryption.tokenEquals("abc123", "abc123"));
	}

	public void testDifferent() {
		assertFalse(TokenEncryption.tokenEquals("abc123", "abc124"));
		assertFalse(TokenEncryption.tokenEquals("abc123", "abc1234"));
	}

	public void testEmptyNeverMatch() {
		assertFalse(TokenEncryption.tokenEquals(null, null));
		assertFalse(TokenEncryption.tokenEquals("", ""));
		assertFalse(TokenEncryption.tokenEquals("abc", null));
		assertFalse(TokenEncryption.tokenEquals(null, "abc"));
	}
}
