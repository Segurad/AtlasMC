package de.atlasmc.util.secrets;

import java.security.Key;
import java.security.cert.Certificate;

import de.atlasmc.util.annotation.ThreadSafe;

/**
 * Manager for handling secrets
 * @implSpec every write call should be synchronized over the instance.
 */
@ThreadSafe
public interface SecretManager {
	
	Key getKey(String alias) throws SecretManagerException;
	
	void setKey(String alias, Key key) throws SecretManagerException;
	
	Certificate getCertificate(String alias) throws SecretManagerException;
	
	/**
	 * Function that persists changes to the store
	 * @throws SecretManagerException
	 */
	void store() throws SecretManagerException;
	
}
