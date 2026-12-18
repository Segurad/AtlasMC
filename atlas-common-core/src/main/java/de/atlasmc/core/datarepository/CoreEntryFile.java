package de.atlasmc.core.datarepository;

import java.util.Arrays;

import de.atlasmc.datarepository.EntryFile;

public class CoreEntryFile implements EntryFile {

	// mutable fields are changed by updates which are synchronized on the owning entry
	private volatile byte[] checksum;
	private volatile long lastTouch;
	private final String file;
	private volatile long size;
	
	public CoreEntryFile(String file, long lastTouch, byte[] checksum, long size) {
		this.file = file;
		this.lastTouch = lastTouch;
		this.checksum = checksum;
		this.size = size;
	}
	
	public void setChecksum(byte[] checksum) {
		this.checksum = checksum;
	}
	
	public void setLastTouch(long lastTouch) {
		this.lastTouch = lastTouch;
	}
	
	public void setSize(long size) {
		this.size = size;
	}
	
	@Override
	public byte[] checksum() {
		return checksum;
	}

	@Override
	public long lastTouch() {
		return lastTouch;
	}

	@Override
	public String file() {
		return file;
	}
	
	@Override
	public long size() {
		return size;
	}

	@Override
	public boolean matchChecksum(byte[] checksum) {
		return Arrays.equals(this.checksum, checksum);
	}

}
