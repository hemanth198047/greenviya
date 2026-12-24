import AsyncStorage from '@react-native-async-storage/async-storage';

// Machine drafted and not yet reviewed by native speakers. Server messages and content stay in English.
export const LANGUAGES = [['en', 'English'], ['hi', 'हिन्दी'], ['kn', 'ಕನ್ನಡ']] as const;
const KEY = 'gv-lang';
const WORDS: Record<string, [hi: string, kn: string]> = {
  'Journal': ['डायरी', 'ದಿನಚರಿ'],
  'Title': ['शीर्षक', 'ಶೀರ್ಷಿಕೆ'],
  'What did you notice?': ['आपने क्या देखा?', 'ನೀವು ಏನು ಗಮನಿಸಿದಿರಿ?'],
  'Save entry': ['प्रविष्टि सहेजें', 'ನಮೂದು ಉಳಿಸಿ'],
  'Observe nature': ['प्रकृति देखें', 'ಪ್ರಕೃತಿ ವೀಕ್ಷಿಸಿ'],
  'Name, if you know it': ['नाम, अगर पता हो', 'ಹೆಸರು, ತಿಳಿದಿದ್ದರೆ'],
  'Notes': ['टिप्पणियाँ', 'ಟಿಪ್ಪಣಿಗಳು'],
  'Retake photo': ['फ़ोटो दोबारा लें', 'ಫೋಟೋ ಮತ್ತೆ ತೆಗೆಯಿರಿ'],
  'Take a photo': ['फ़ोटो लें', 'ಫೋಟೋ ತೆಗೆಯಿರಿ'],
  'Photo to attach': ['जोड़ने की फ़ोटो', 'ಲಗತ್ತಿಸುವ ಫೋಟೋ'],
  'Share with the community': ['समुदाय से साझा करें', 'ಸಮುದಾಯದೊಂದಿಗೆ ಹಂಚಿ'],
  'Save observation': ['अवलोकन सहेजें', 'ವೀಕ್ಷಣೆ ಉಳಿಸಿ'],
  'Tree inspections': ['पेड़ों की जाँच', 'ಮರಗಳ ಪರಿಶೀಲನೆ'],
  'Height in cm (optional)': ['ऊँचाई सेमी में (वैकल्पिक)', 'ಎತ್ತರ ಸೆಂ.ಮೀ (ಐಚ್ಛಿಕ)'],
  'Record as alive': ['जीवित दर्ज करें', 'ಜೀವಂತ ಎಂದು ದಾಖಲಿಸಿ'],
  'Record as dead': ['सूखा दर्ज करें', 'ಸತ್ತಿದೆ ಎಂದು ದಾಖಲಿಸಿ'],
  'Projects': ['परियोजनाएँ', 'ಯೋಜನೆಗಳು'],
  'Note (optional)': ['टिप्पणी (वैकल्पिक)', 'ಟಿಪ್ಪಣಿ (ಐಚ್ಛಿಕ)'],
  'Record': ['दर्ज करें', 'ದಾಖಲಿಸಿ'],
  'Last photo taken': ['पिछली ली गई फ़ोटो', 'ಕೊನೆಯ ಫೋಟೋ'],
  'History': ['इतिहास', 'ಇತಿಹಾಸ'],
  'New plant nickname': ['नए पौधे का उपनाम', 'ಹೊಸ ಸಸ್ಯದ ಅಡ್ಡಹೆಸರು'],
  'Search species (optional)': ['प्रजाति खोजें (वैकल्पिक)', 'ಪ್ರಭೇದ ಹುಡುಕಿ (ಐಚ್ಛಿಕ)'],
  'Add plant': ['पौधा जोड़ें', 'ಸಸ್ಯ ಸೇರಿಸಿ'],
  'My Garden': ['मेरा बगीचा', 'ನನ್ನ ತೋಟ'],
  'New garden name': ['नए बगीचे का नाम', 'ಹೊಸ ತೋಟದ ಹೆಸರು'],
  'Create garden': ['बगीचा बनाएँ', 'ತೋಟ ರಚಿಸಿ'],
  'Plants': ['पौधे', 'ಸಸ್ಯಗಳು'],
  'Search': ['खोजें', 'ಹುಡುಕಿ'],
  'Alerts': ['सूचनाएँ', 'ಸೂಚನೆಗಳು'],
  'Waiting to send': ['भेजना बाकी', 'ಕಳುಹಿಸಲು ಬಾಕಿ'],
  'Send now': ['अभी भेजें', 'ಈಗ ಕಳುಹಿಸಿ'],
  'Discard': ['हटा दें', 'ತ್ಯಜಿಸಿ'],
  'More': ['और', 'ಇನ್ನಷ್ಟು'],
  'Turn on reminders': ['याद-सूचनाएँ चालू करें', 'ನೆನಪೋಲೆ ಆನ್ ಮಾಡಿ'],
  'Sign out': ['साइन आउट', 'ಸೈನ್ ಔಟ್'],
  'Your name': ['आपका नाम', 'ನಿಮ್ಮ ಹೆಸರು'],
  'Email': ['ईमेल', 'ಇಮೇಲ್'],
  'Password (at least 10 characters)': ['पासवर्ड (कम से कम 10 अक्षर)', 'ಪಾಸ್‌ವರ್ಡ್ (ಕನಿಷ್ಠ 10 ಅಕ್ಷರ)'],
  'Password': ['पासवर्ड', 'ಪಾಸ್‌ವರ್ಡ್'],
  'I am 18 or older': ['मेरी उम्र 18 या अधिक है', 'ನನ್ನ ವಯಸ್ಸು 18 ಅಥವಾ ಹೆಚ್ಚು'],
  'Create account': ['खाता बनाएँ', 'ಖಾತೆ ತೆರೆಯಿರಿ'],
  'Sign in': ['साइन इन करें', 'ಸೈನ್ ಇನ್'],
  'I already have an account': ['मेरा खाता पहले से है', 'ನನ್ನ ಖಾತೆ ಈಗಾಗಲೇ ಇದೆ'],
  'Create a new account': ['नया खाता बनाएँ', 'ಹೊಸ ಖಾತೆ ತೆರೆಯಿರಿ'],
  'Forgot your password?': ['पासवर्ड भूल गए?', 'ಪಾಸ್‌ವರ್ಡ್ ಮರೆತಿರಾ?'],
  'Today': ['आज', 'ಇಂದು'],
  'Done': ['हो गया', 'ಮುಗಿದಿದೆ'],
  'No plant care due.': ['पौधों का कोई काम बाकी नहीं।', 'ಸಸ್ಯ ಆರೈಕೆ ಬಾಕಿ ಇಲ್ಲ.'],
  'My tasks': ['मेरे काम', 'ನನ್ನ ಕೆಲಸಗಳು'],
  'New task for today': ['आज का नया काम', 'ಇಂದಿನ ಹೊಸ ಕೆಲಸ'],
  'Add task': ['काम जोड़ें', 'ಕೆಲಸ ಸೇರಿಸಿ'],
  'Plant encyclopedia': ['पौध विश्वकोश', 'ಸಸ್ಯ ವಿಶ್ವಕೋಶ'],
  'Offline: showing the saved copy.': ['ऑफ़लाइन: सहेजी प्रति दिखाई जा रही है।', 'ಆಫ್‌ಲೈನ್: ಉಳಿಸಿದ ಪ್ರತಿ ತೋರಿಸಲಾಗುತ್ತಿದೆ.'],
  'Saved on this phone; it will be sent later.': ['इस फ़ोन पर सहेजा गया; बाद में भेजा जाएगा।', 'ಈ ಫೋನ್‌ನಲ್ಲಿ ಉಳಿಸಲಾಗಿದೆ; ನಂತರ ಕಳುಹಿಸಲಾಗುತ್ತದೆ.'],
  'Delete my account': ['मेरा खाता मिटाएँ', 'ನನ್ನ ಖಾತೆ ಅಳಿಸಿ'],
  'Privacy policy': ['गोपनीयता नीति', 'ಗೌಪ್ಯತಾ ನೀತಿ'],
  'Your password': ['आपका पासवर्ड', 'ನಿಮ್ಮ ಪಾಸ್‌ವರ್ಡ್'],
  'This permanently deletes your account, the gardens you own and everything in them. It cannot be undone.': ['इससे आपका खाता, आपके बगीचे और उनमें सब कुछ हमेशा के लिए मिट जाएगा। इसे वापस नहीं किया जा सकता।', 'ಇದು ನಿಮ್ಮ ಖಾತೆ, ನಿಮ್ಮ ತೋಟಗಳು ಮತ್ತು ಅವುಗಳಲ್ಲಿರುವ ಎಲ್ಲವನ್ನೂ ಶಾಶ್ವತವಾಗಿ ಅಳಿಸುತ್ತದೆ. ಹಿಂಪಡೆಯಲಾಗದು.'],
  'Cancel': ['रद्द करें', 'ರದ್ದುಮಾಡಿ'],
  'Language': ['भाषा', 'ಭಾಷೆ'],
  "Nickname": ["उपनाम", "ಅಡ್ಡಹೆಸರು"],
  "Save notes": ["टिप्पणियाँ सहेजें", "ಟಿಪ್ಪಣಿ ಉಳಿಸಿ"],
  "Keep my version": ["मेरा संस्करण रखें", "ನನ್ನ ಆವೃತ್ತಿ ಉಳಿಸಿ"],
};

let current = 'en';
export const language = () => current;
export async function loadLanguage() { current = (await AsyncStorage.getItem(KEY)) ?? 'en'; return current; }
export async function setLanguage(code: string) { current = code; await AsyncStorage.setItem(KEY, code); }
export function t(word: string) {
  const entry = WORDS[word];
  return (current === 'hi' ? entry?.[0] : current === 'kn' ? entry?.[1] : undefined) ?? word;
}
