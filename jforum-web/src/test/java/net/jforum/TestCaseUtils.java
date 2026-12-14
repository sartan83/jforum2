/*
 * Copyright (c) JForum Team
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
 * This file creation date: 29/09/2004 - 18:16:46
 * The JForum Project
 * http://www.jforum.net
 */
package net.jforum;

import java.io.File;
import java.io.IOException;
import java.sql.Connection;
import java.sql.Statement;
import java.util.Iterator;
import java.util.List;

import net.jforum.dao.DataAccessDriver;
import net.jforum.util.DbUtils;
import net.jforum.util.I18n;
import net.jforum.util.preferences.ConfigKeys;
import net.jforum.util.preferences.SystemGlobals;
import net.jforum.view.install.ParseDBDumpFile;
import net.jforum.view.install.ParseDBStructFile;
import freemarker.template.Configuration;

/**
 * General utilities for the test cases.
 * 
 * @author Rafael Steil
 * @version $Id: TestCaseUtils.java,v 1.23 2007/09/19 05:43:23 rafaelsteil Exp $
 */
public class TestCaseUtils
{
	private static TestCaseUtils utils = new TestCaseUtils();
	private static boolean dbSchemaLoaded = false;
	private String rootDir;
	
	private TestCaseUtils() {}
	
	public static void loadEnvironment() throws Exception
	{
		utils.init();
	}
	
	/**
	 * Inits the database stuff using an in-memory HSQLDB instance. 
	 * Must be called <b>after</b> #loadEnvironment
	 * 
	 * @throws Exception
	 */
	public static void initDatabaseImplementation() throws Exception
	{
		String configDir = SystemGlobals.getValue(ConfigKeys.CONFIG_DIR);
		SystemGlobals.setValue(ConfigKeys.DATABASE_DRIVER_NAME, "hsqldb");
		SystemGlobals.setValue(ConfigKeys.DATABASE_CONNECTION_IMPLEMENTATION, "net.jforum.SimpleConnection");
		SystemGlobals.setValue(ConfigKeys.DATABASE_CONNECTION_DRIVER, "org.hsqldb.jdbcDriver");
		SystemGlobals.setValue(ConfigKeys.DATABASE_CONNECTION_STRING, "jdbc:hsqldb:mem:jforumtest");
		SystemGlobals.setValue(ConfigKeys.DAO_DRIVER, "net.jforum.dao.hsqldb.HsqldbDataAccessDriver");
		SystemGlobals.setValue(ConfigKeys.SQL_QUERIES_DRIVER, configDir + "/database/hsqldb/hsqldb.sql");
		
		SystemGlobals.loadQueries(SystemGlobals.getValue(ConfigKeys.SQL_QUERIES_GENERIC));
		SystemGlobals.loadQueries(SystemGlobals.getValue(ConfigKeys.SQL_QUERIES_DRIVER));
        
		ConfigLoader.createLoginAuthenticator();

		// Start the dao.driver implementation
		String driver = SystemGlobals.getValue(ConfigKeys.DAO_DRIVER);
		Class c = Class.forName(driver);
		DataAccessDriver d = (DataAccessDriver)c.getDeclaredConstructor().newInstance();
		DataAccessDriver.init(d);
        
		DBConnection.createInstance();
		DBConnection.getImplementation().init();

		if (!dbSchemaLoaded) {
			loadHsqldbSchema(configDir);
			dbSchemaLoaded = true;
		}
	}

	private static void loadHsqldbSchema(String configDir) throws Exception
	{
		Connection conn = DBConnection.getImplementation().getConnection();
		try {
			List structStatements = ParseDBStructFile.parse(configDir + "/database/hsqldb/hsqldb_db_struct.sql");
			executeStatements(conn, structStatements);

			// Tables present in MySQL/PostgreSQL schemas but omitted in legacy hsqldb_db_struct.sql
			Statement s = conn.createStatement();
			try {
				s.executeUpdate("DROP TABLE IF EXISTS jforum_mail_integration");
				s.executeUpdate("CREATE TABLE jforum_mail_integration ("
					+ "forum_id INT NOT NULL, "
					+ "forum_email VARCHAR(100) NOT NULL, "
					+ "pop_username VARCHAR(100) NOT NULL, "
					+ "pop_password VARCHAR(100) NOT NULL, "
					+ "pop_host VARCHAR(100) NOT NULL, "
					+ "pop_port INT DEFAULT 110, "
					+ "pop_ssl INT DEFAULT 0)");
				s.executeUpdate("DROP TABLE IF EXISTS jforum_api");
				s.executeUpdate("CREATE TABLE jforum_api ("
					+ "api_id INT GENERATED BY DEFAULT AS IDENTITY (start with 1) PRIMARY KEY, "
					+ "api_key VARCHAR(32) NOT NULL, "
					+ "api_validity TIMESTAMP NOT NULL)");
			}
			finally {
				DbUtils.close(s);
			}

			List dumpStatements = ParseDBDumpFile.parse(configDir + "/database/hsqldb/hsqldb_data_dump.sql");
			executeStatements(conn, dumpStatements);
		}
		finally {
			DBConnection.getImplementation().releaseConnection(conn);
		}
	}

	private static void executeStatements(Connection conn, List statements) throws Exception
	{
		for (Iterator iter = statements.iterator(); iter.hasNext(); ) {
			String query = (String)iter.next();
			if (query == null || "".equals(query.trim())) {
				continue;
			}
			Statement s = conn.createStatement();
			try {
				if (query.trim().toUpperCase().startsWith("SELECT")) {
					s.executeQuery(query);
				}
				else {
					s.executeUpdate(query);
				}
			}
			finally {
				DbUtils.close(s);
			}
		}
	}
	
	public static String getRootDir()
	{
		if (utils.rootDir == null) {
			File candidate = new File("src/main/webapp");
			if (!candidate.exists()) {
				candidate = new File("jforum-web/src/main/webapp");
			}
			utils.rootDir = candidate.getAbsolutePath();
		}
		
		return utils.rootDir;
	}
	
	private void init() throws IOException 
	{
		getRootDir();
		SystemGlobals.initGlobals(this.rootDir, this.rootDir
			+ "/WEB-INF/config/SystemGlobals.properties");
		
		if (new File(SystemGlobals.getValue(ConfigKeys.INSTALLATION_CONFIG)).exists()) {
        	SystemGlobals.loadAdditionalDefaults(SystemGlobals.getValue(ConfigKeys.INSTALLATION_CONFIG));
        }
		
		// Configure the template engine
        Configuration templateCfg = new Configuration();
        templateCfg.setDirectoryForTemplateLoading(new File(SystemGlobals.getApplicationPath()
        	+ "/templates"));
        templateCfg.setTemplateUpdateDelay(0);
        JForumExecutionContext.setTemplateConfig(templateCfg);

		I18n.load();
	}
}
