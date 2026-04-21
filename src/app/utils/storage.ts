/**
 * Encrypted storage utilities for financial data
 * All data is encrypted before being stored in localStorage
 */

import { EncryptionService } from './encryption';

export interface FinancialEntry {
  id: string;
  date: string;
  description: string;
  amount: number;
  type: 'income' | 'expense' | 'savings';
  category?: string;
}

export interface StorageData {
  entries: FinancialEntry[];
  passwordTime: string; // Format: "HH:MM"
  deviceKey: string;
}

const STORAGE_KEY = 'sys_clock_prefs';
const DEFAULT_PASSWORD_TIME = '03:33';

export class SecureStorage {
  private static memoryCache: StorageData | null = null;

  /**
   * Initialize storage with default values
   */
  static async initialize(): Promise<void> {
    const existing = localStorage.getItem(STORAGE_KEY);
    if (!existing) {
      const deviceKey = EncryptionService.generateDeviceKey();
      const defaultData: StorageData = {
        entries: [],
        passwordTime: DEFAULT_PASSWORD_TIME,
        deviceKey,
      };
      await this.save(defaultData);
    }
  }

  /**
   * Get device key (used for encryption password)
   */
  private static async getDeviceKey(): Promise<string> {
    const stored = localStorage.getItem(STORAGE_KEY);
    if (!stored) {
      await this.initialize();
      return this.getDeviceKey();
    }

    try {
      // Device key is stored in plain text as part of encryption scheme
      // The actual financial data is encrypted with device key
      const data = JSON.parse(stored);
      return data.deviceKey || EncryptionService.generateDeviceKey();
    } catch {
      const newKey = EncryptionService.generateDeviceKey();
      localStorage.setItem(STORAGE_KEY, JSON.stringify({ deviceKey: newKey }));
      return newKey;
    }
  }

  /**
   * Save encrypted data to storage
   */
  static async save(data: StorageData): Promise<void> {
    try {
      const deviceKey = data.deviceKey;
      const dataToEncrypt = {
        entries: data.entries,
        passwordTime: data.passwordTime,
      };

      const encrypted = await EncryptionService.encrypt(
        JSON.stringify(dataToEncrypt),
        deviceKey
      );

      const storageObject = {
        deviceKey,
        data: encrypted,
      };

      localStorage.setItem(STORAGE_KEY, JSON.stringify(storageObject));
      this.memoryCache = data;
    } catch (error) {
      console.error('Failed to save data:', error);
      throw error;
    }
  }

  /**
   * Load and decrypt data from storage
   */
  static async load(): Promise<StorageData> {
    if (this.memoryCache) {
      return this.memoryCache;
    }

    const stored = localStorage.getItem(STORAGE_KEY);
    if (!stored) {
      await this.initialize();
      return this.load();
    }

    try {
      const storageObject = JSON.parse(stored);
      const deviceKey = storageObject.deviceKey;

      if (!storageObject.data) {
        // No encrypted data yet, return default
        return {
          entries: [],
          passwordTime: DEFAULT_PASSWORD_TIME,
          deviceKey,
        };
      }

      const decrypted = await EncryptionService.decrypt(storageObject.data, deviceKey);
      const parsedData = JSON.parse(decrypted);

      const result: StorageData = {
        entries: parsedData.entries || [],
        passwordTime: parsedData.passwordTime || DEFAULT_PASSWORD_TIME,
        deviceKey,
      };

      this.memoryCache = result;
      return result;
    } catch (error) {
      console.error('Failed to load data:', error);
      // Return default on error
      const deviceKey = await this.getDeviceKey();
      return {
        entries: [],
        passwordTime: DEFAULT_PASSWORD_TIME,
        deviceKey,
      };
    }
  }

  /**
   * Clear all financial data from memory (panic wipe)
   */
  static panicWipe(): void {
    this.memoryCache = null;
  }

  /**
   * Update password time
   */
  static async updatePasswordTime(newTime: string): Promise<void> {
    const data = await this.load();
    data.passwordTime = newTime;
    await this.save(data);
  }

  /**
   * Add a financial entry
   */
  static async addEntry(entry: Omit<FinancialEntry, 'id'>): Promise<void> {
    const data = await this.load();
    const newEntry: FinancialEntry = {
      ...entry,
      id: `${Date.now()}_${Math.random().toString(36).substr(2, 9)}`,
    };
    data.entries.unshift(newEntry);
    await this.save(data);
  }

  /**
   * Delete a financial entry
   */
  static async deleteEntry(id: string): Promise<void> {
    const data = await this.load();
    data.entries = data.entries.filter(e => e.id !== id);
    await this.save(data);
  }

  /**
   * Update a financial entry
   */
  static async updateEntry(id: string, updates: Partial<FinancialEntry>): Promise<void> {
    const data = await this.load();
    const index = data.entries.findIndex(e => e.id === id);
    if (index !== -1) {
      data.entries[index] = { ...data.entries[index], ...updates };
      await this.save(data);
    }
  }

  /**
   * Get password time
   */
  static async getPasswordTime(): Promise<string> {
    const data = await this.load();
    return data.passwordTime;
  }
}
