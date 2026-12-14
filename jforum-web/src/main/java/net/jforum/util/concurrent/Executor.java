package net.jforum.util.concurrent;

import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import org.apache.log4j.Logger;

public class Executor
{
	private static final Logger logger = Logger.getLogger(Executor.class);
	private static final ThreadPoolExecutor executor = new ThreadPoolExecutor(
			2, 10, 10L, TimeUnit.MINUTES, new LinkedBlockingQueue<>());

	public static void execute(Runnable runnable) {
		try {
			executor.execute(runnable);
		}
		catch (Exception e) {
			logger.error("Exception while running task: " + e, e);
		}
	}
}
