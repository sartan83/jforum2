/*
 * Copyright (c) 2003, Rafael Steil
 * All rights reserved.
 * 
 * Redistribution and use in source and binary forms, 
 * with or without modification, are permitted provided 
 * that the following conditions are met:
 * 
 * 1) Redistributions of source code must retain the above 
 * copyright notice, this list of conditions and the 
 * following  disclaimer.
 * 2)  Redistributions in binary form must reproduce the 
 * above copyright notice, this list of conditions and 
 * the following disclaimer in the documentation and/or 
 * other materials provided with the distribution.
 * 3) Neither the name of "Rafael Steil" nor 
 * the names of its contributors may be used to endorse 
 * or promote products derived from this software without 
 * specific prior written permission.
 * 
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT 
 * HOLDERS AND CONTRIBUTORS "AS IS" AND ANY 
 * EXPRESS OR IMPLIED WARRANTIES, INCLUDING, 
 * BUT NOT LIMITED TO, THE IMPLIED WARRANTIES OF 
 * MERCHANTABILITY AND FITNESS FOR A PARTICULAR 
 * PURPOSE ARE DISCLAIMED. IN NO EVENT SHALL 
 * THE COPYRIGHT OWNER OR CONTRIBUTORS BE LIABLE 
 * FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, 
 * EXEMPLARY, OR CONSEQUENTIAL DAMAGES 
 * (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF 
 * SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, 
 * OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER 
 * CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER 
 * IN CONTRACT, STRICT LIABILITY, OR TORT 
 * (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN 
 * ANY WAY OUT OF THE USE OF THIS SOFTWARE, EVEN IF 
 * ADVISED OF THE POSSIBILITY OF SUCH DAMAGE
 * 
 * This file creation date: 30/09/2004 - 12:50:46
 * The JForum Project
 * http://www.jforum.net
 */
package net.jforum.util;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import junit.framework.TestCase;
import net.jforum.JForumExecutionContext;
import net.jforum.SessionFacade;
import net.jforum.TestCaseUtils;
import net.jforum.cache.DefaultCacheEngine;
import net.jforum.context.ForumContext;
import net.jforum.context.JForumContext;
import net.jforum.context.RequestContext;
import net.jforum.context.ResponseContext;
import net.jforum.context.web.WebRequestContext;
import net.jforum.context.web.WebResponseContext;
import net.jforum.entities.UserSession;
import net.jforum.http.FakeHttpRequest;
import net.jforum.http.FakeHttpResponse;
import net.jforum.util.preferences.ConfigKeys;
import net.jforum.util.preferences.SystemGlobals;

/**
 * @author Rafael Steil
 * @version $Id: I18nTest.java,v 1.4 2005/07/26 03:04:41 rafaelsteil Exp $
 */
public class I18nTest extends TestCase
{
	private static final String SESSION_ID = "1";
	private UserSession us;
	private File tempResourceDir;
	
	/**
	 * @see TestCase#setUp()
	 */
	protected void setUp() throws Exception
	{
		TestCaseUtils.loadEnvironment();

		DefaultCacheEngine cacheEngine = new DefaultCacheEngine();
		cacheEngine.init();
		new SessionFacade().setCacheEngine(cacheEngine);

		RequestContext requestContext = new WebRequestContext(new FakeHttpRequest() {
			public String getRequestURI() {
				return "/jforum.page";
			}
		});
		ResponseContext responseContext = new WebResponseContext(new FakeHttpResponse());
		ForumContext forumContext = new JForumContext(
			requestContext.getContextPath(),
			SystemGlobals.getValue(ConfigKeys.SERVLET_EXTENSION),
			requestContext,
			responseContext,
			false
		);
		JForumExecutionContext ex = JForumExecutionContext.get();
		ex.setForumContext(forumContext);
		JForumExecutionContext.set(ex);

		this.tempResourceDir = Files.createTempDirectory("jforum-i18n-test").toFile();
		String localesRelDir = SystemGlobals.getValue(ConfigKeys.LOCALES_DIR);
		File localesDir = new File(this.tempResourceDir, localesRelDir);
		localesDir.mkdirs();

		String localesNames = SystemGlobals.getValue(ConfigKeys.LOCALES_NAMES);
		writeFile(new File(localesDir, localesNames),
			"default = default.properties\n"
			+ "cheese = cheese.properties\n"
			+ "orange = orange.properties\n");

		writeFile(new File(localesDir, "default.properties"),
			"defaultKey1 = default value 1\n"
			+ "defaultKey2 = default value 2\n"
			+ "defaultKey3 = default value 3\n"
			+ "defaultKey4 = default value 4\n"
			+ "defaultKey5 = default value 5\n");

		writeFile(new File(localesDir, "cheese.properties"),
			"defaultKey1 = default cheese 1\n"
			+ "defaultKey2 = default cheese 2\n"
			+ "defaultKey3 = default cheese 3\n"
			+ "defaultKey4 = default cheese 4\n");

		writeFile(new File(localesDir, "orange.properties"),
			"defaultKey1 = default orange 1\n"
			+ "defaultKey2 = default orange 2\n"
			+ "defaultKey3 = default orange 3\n"
			+ "orange = orange is not cheese\n");

		SystemGlobals.setValue(ConfigKeys.RESOURCE_DIR, this.tempResourceDir.getAbsolutePath());
		SystemGlobals.setValue(ConfigKeys.I18N_DEFAULT_ADMIN, "default");
		SystemGlobals.setValue(ConfigKeys.I18N_DEFAULT, "default");
		
		this.us = new UserSession();
		this.us.setSessionId(SESSION_ID);
		SessionFacade.add(this.us, SESSION_ID);
		
		I18n.reset();
		I18n.load();
	}

	protected void tearDown() throws Exception
	{
		JForumExecutionContext.finish();
		deleteRecursively(this.tempResourceDir);
		TestCaseUtils.loadEnvironment();
		I18n.reset();
		I18n.load();
	}

	private static void writeFile(File file, String content) throws Exception
	{
		try (Writer w = new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.ISO_8859_1)) {
			w.write(content);
		}
	}

	private static void deleteRecursively(File f)
	{
		if (f == null || !f.exists()) {
			return;
		}
		if (f.isDirectory()) {
			File[] children = f.listFiles();
			if (children != null) {
				for (File c : children) {
					deleteRecursively(c);
				}
			}
		}
		f.delete();
	}
	
	public void testLoad() throws Exception
	{
		assertTrue(I18n.contains("default"));
	}
	
	public void testDefaultKeys()
	{
		assertEquals("default value 1", I18n.getMessage("defaultKey1", this.us));
		assertEquals("default value 2", I18n.getMessage("defaultKey2", this.us));
		assertEquals("default value 3", I18n.getMessage("defaultKey3", this.us));
		assertEquals("default value 4", I18n.getMessage("defaultKey4", this.us));
		assertEquals("default value 5", I18n.getMessage("defaultKey5", this.us));
	}
	
	public void testLoadCheese() throws Exception
	{
		I18n.load("cheese");
		assertTrue(I18n.contains("cheese"));
	}
	
	public void testCheeseKeys()
	{
		I18n.load("cheese");
		this.us.setLang("cheese");
		assertEquals("default cheese 1", I18n.getMessage("defaultKey1", this.us));
		assertEquals("default cheese 2", I18n.getMessage("defaultKey2", this.us));
		assertEquals("default cheese 3", I18n.getMessage("defaultKey3", this.us));
		assertEquals("default cheese 4", I18n.getMessage("defaultKey4", this.us));
		assertEquals("default value 5", I18n.getMessage("defaultKey5", this.us));
	}
	
	public void testLoadOrange() throws Exception
	{
		I18n.load("orange");
		assertTrue(I18n.contains("orange"));
	}
	
	public void testOrangeKeys()
	{
		I18n.load("orange");
		this.us.setLang("orange");
		assertEquals("default orange 1", I18n.getMessage("defaultKey1", this.us));
		assertEquals("default orange 2", I18n.getMessage("defaultKey2", this.us));
		assertEquals("default orange 3", I18n.getMessage("defaultKey3", this.us));
		assertEquals("default value 4", I18n.getMessage("defaultKey4", this.us));
		assertEquals("default value 5", I18n.getMessage("defaultKey5", this.us));
		assertEquals("orange is not cheese", I18n.getMessage("orange", this.us));
	}
	
	public void testGetMessageWithLocale()
	{
		I18n.load("cheese");
		I18n.load("orange");
		assertEquals("default value 1", I18n.getMessage("default", "defaultKey1"));
		assertEquals("default cheese 1", I18n.getMessage("cheese", "defaultKey1"));
		assertEquals("default orange 1", I18n.getMessage("orange", "defaultKey1"));
		assertNull(I18n.getMessage("default", "orange"));
	}
	
	public void testRest()
	{
		I18n.reset();
		assertFalse(I18n.contains("default"));
		assertFalse(I18n.contains("orange"));
		assertFalse(I18n.contains("cheese"));
	}
	
	public void testMergeCheeseOrange() throws Exception
	{
		this.testRest();
		I18n.load("cheese", "orange");
		assertTrue(I18n.contains("cheese"));
		assertTrue(I18n.contains("orange"));
		assertEquals("default cheese 1", I18n.getMessage("cheese", "defaultKey1"));
		assertEquals("orange is not cheese", I18n.getMessage("cheese", "orange"));
	}
	
	public void testOrangeIsDefault() throws Exception
	{
		this.testRest();
		SystemGlobals.setValue(ConfigKeys.I18N_DEFAULT, "orange");
		I18n.load();
		assertTrue(I18n.contains("default"));
		assertTrue(I18n.contains("orange"));
		this.testOrangeKeys();
	}
}
