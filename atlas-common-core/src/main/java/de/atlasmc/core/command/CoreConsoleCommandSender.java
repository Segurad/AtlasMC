package de.atlasmc.core.command;

import java.io.Console;
import java.util.Scanner;

import de.atlasmc.chat.Chat;
import de.atlasmc.chat.ChatUtil;
import de.atlasmc.chat.component.ChatComponent;
import de.atlasmc.command.ConsoleCommandSender;
import de.atlasmc.permission.Permission;

public class CoreConsoleCommandSender implements ConsoleCommandSender {

	private final Console console;
	private final Scanner scanner;
	private volatile boolean colorConsole = true;
	
	public CoreConsoleCommandSender() {
		this.console = System.console();
		if (console == null) {
			this.scanner = new Scanner(System.in);
		} else {
			this.scanner = null;
		}
	}
	
	@Override
	public String readLine() {
		return console != null ? console.readLine() : scannerReadLine(null);
	}
	
	/**
	 * Reads a line without echoing the input if a console is present.
	 * The mask character can not be displayed by the system console and is ignored.
	 */
	@Override
	public String readLine(String prompt, Character mask) {
		if (console == null)
			return scannerReadLine(prompt);
		char[] rawPW = console.readPassword("%s", prompt);
		if (rawPW == null)
			return null;
		return new String(rawPW);
	}
	
	@Override
	public String readLine(String prompt) {
		if (console == null)
			return scannerReadLine(prompt);
		return console.readLine("%s", prompt);
	}
	
	/**
	 * Reads a line without echoing the input if a console is present.
	 * The mask character can not be displayed by the system console and is ignored.
	 */
	@Override
	public String readLine(Character mask) {
		if (console == null)
			return scannerReadLine(null);
		char[] rawPW = console.readPassword();
		if (rawPW == null)
			return null;
		return new String(rawPW);
	}
	
	/**
	 * Reads a line from the scanner
	 * @param prompt to print or null
	 * @return line or null if the end of the input is reached
	 */
	private synchronized String scannerReadLine(String prompt) {
		if (prompt != null) {
			System.out.print(prompt);
			System.out.flush();
		}
		return scanner.hasNextLine() ? scanner.nextLine() : null;
	}
	
	@Override
	public Permission getPermission(CharSequence permission) {
		return null;
	}
	
	@Override
	public boolean hasPermission(CharSequence permission) {
		return true;
	}

	@Override
	public void sendMessage(Chat chat, boolean overlay) {
		if (colorConsole) {
			internalSend(ChatUtil.componentToConsole(chat.toComponent()));
		} else {
			internalSend(chat.toRawText());
		}
	}

	@Override
	public void sendMessage(String message) {
		if (colorConsole) {
			sendMessage(ChatUtil.legacyToComponent(message));
		} else {
			internalSend(ChatUtil.legacyToRawText(message));
		}
	}
	
	private void sendMessage(ChatComponent chat) {
		internalSend(ChatUtil.componentToConsole(chat));
	}
	
	private void internalSend(String message) {
		System.out.println(message);
	}
	
	@Override
	public boolean hasColors() {
		return colorConsole;
	}
	
	@Override
	public void setUseColor(boolean colors) {
		this.colorConsole = colors;
	}

}
