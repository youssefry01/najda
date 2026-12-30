/** What a dispatcher types -> what is stored: Arabic digits become Latin ones, spaces and dashes disappear. */
export function normalizeCallerPhone(raw: string): string {
  return raw.replace(/[٠-٩]/g, (digit) => String("٠١٢٣٤٥٦٧٨٩".indexOf(digit))).replace(/[\s().-]/g, "");
}

/** Mobile, landline or short number, with or without a country code. */
export const isCallerPhone = (phone: string): boolean => /^\+?\d{3,15}$/.test(phone);
