package net.jforum.util;

import java.awt.Color;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.OutputStream;
import java.security.SecureRandom;

import javax.imageio.ImageIO;

import net.jforum.JForumExecutionContext;
import net.jforum.SessionFacade;
import net.jforum.util.preferences.ConfigKeys;
import net.jforum.util.preferences.SystemGlobals;

import org.apache.log4j.Logger;

/**
 * Pure JDK 21 image CAPTCHA generator replacing legacy JCaptcha.
 */
public class Captcha
{
	private static final Logger logger = Logger.getLogger(Captcha.class);
	private static final Captcha classInstance = new Captcha();
	private static final SecureRandom RANDOM = new SecureRandom();

	public static final class CaptchaChallenge
	{
		private final String answer;
		private final BufferedImage image;

		public CaptchaChallenge(String answer, BufferedImage image)
		{
			this.answer = answer;
			this.image = image;
		}

		public BufferedImage getChallenge()
		{
			return this.image;
		}

		public boolean validateResponse(String response)
		{
			if (response == null) {
				return false;
			}
			if (SystemGlobals.getBoolValue(ConfigKeys.CAPTCHA_IGNORE_CASE)) {
				return this.answer.equalsIgnoreCase(response.trim());
			}
			return this.answer.equals(response.trim());
		}
	}

	public static Captcha getInstance()
	{
		return classInstance;
	}

	public CaptchaChallenge getNextImageCaptcha()
	{
		String chars = SystemGlobals.getBoolValue(ConfigKeys.CAPTCHA_IGNORE_CASE)
				? "23456789abcdefghjkmnpqrstuvwxyz"
				: "23456789ABCDEFGHJKMNPQRSTUVWXYZabcdefghjkmnpqrstuvwxyz";

		int width = Math.max(120, SystemGlobals.getIntValue(ConfigKeys.CAPTCHA_WIDTH));
		int height = Math.max(40, SystemGlobals.getIntValue(ConfigKeys.CAPTCHA_HEIGHT));
		int minWords = Math.max(4, SystemGlobals.getIntValue(ConfigKeys.CAPTCHA_MIN_WORDS));
		int maxWords = Math.max(minWords, SystemGlobals.getIntValue(ConfigKeys.CAPTCHA_MAX_WORDS));
		int fontSize = Math.max(20, SystemGlobals.getIntValue(ConfigKeys.CAPTCHA_MIN_FONT_SIZE));

		int length = minWords + (maxWords > minWords ? RANDOM.nextInt(maxWords - minWords + 1) : 0);
		StringBuilder word = new StringBuilder(length);
		for (int i = 0; i < length; i++) {
			word.append(chars.charAt(RANDOM.nextInt(chars.length())));
		}

		BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = image.createGraphics();
		try {
			g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
			g.setPaint(new GradientPaint(0, 0, Color.LIGHT_GRAY, width, height, Color.WHITE));
			g.fillRect(0, 0, width, height);

			g.setColor(new Color(180, 180, 200));
			for (int i = 0; i < 8; i++) {
				g.drawLine(RANDOM.nextInt(width), RANDOM.nextInt(height), RANDOM.nextInt(width), RANDOM.nextInt(height));
			}

			g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, fontSize));
			int step = Math.max(18, (width - 20) / Math.max(1, length));
			for (int i = 0; i < word.length(); i++) {
				g.setColor(new Color(RANDOM.nextInt(120), RANDOM.nextInt(120), RANDOM.nextInt(120)));
				int x = 12 + i * step;
				int y = (height / 2) + (fontSize / 3) + RANDOM.nextInt(7) - 3;
				g.drawString(String.valueOf(word.charAt(i)), x, y);
			}
		}
		finally {
			g.dispose();
		}

		return new CaptchaChallenge(word.toString(), image);
	}

	public void writeCaptchaImage()
	{
		BufferedImage image = SessionFacade.getUserSession().getCaptchaImage();

		if (image == null) {
			return;
		}

		try (OutputStream outputStream = JForumExecutionContext.getResponse().getOutputStream()) {
			ImageIO.write(image, "jpg", outputStream);
		}
		catch (IOException ex) {
			logger.error(ex);
		}
	}
}
