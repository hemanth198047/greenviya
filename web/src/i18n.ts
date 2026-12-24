// Interface text in Hindi and Kannada. Server messages, content and values people enter stay as written.
import { MORE } from './words';

export const LANGUAGES = [['en', 'English'], ['hi', 'हिन्दी'], ['kn', 'ಕನ್ನಡ']] as const;

const WORDS: Record<string, [hi: string, kn: string]> = {
  'Home': ['होम', 'ಮುಖಪುಟ'], 'My Garden': ['मेरा बगीचा', 'ನನ್ನ ತೋಟ'], 'Tasks': ['काम', 'ಕೆಲಸಗಳು'],
  'Explore': ['पौधे खोजें', 'ಸಸ್ಯಗಳನ್ನು ಹುಡುಕಿ'], 'Identify': ['पहचानें', 'ಗುರುತಿಸಿ'], 'What to grow': ['क्या उगाएँ', 'ಏನು ಬೆಳೆಸಲಿ'],
  'Companion': ['सहायक', 'ಸಹಾಯಕ'], 'Community': ['समुदाय', 'ಸಮುದಾಯ'], 'Projects': ['परियोजनाएँ', 'ಯೋಜನೆಗಳು'],
  'Organisations': ['संगठन', 'ಸಂಸ್ಥೆಗಳು'], 'Market': ['बाज़ार', 'ಮಾರುಕಟ್ಟೆ'], 'Places': ['जगहें', 'ಸ್ಥಳಗಳು'],
  'Biodiversity': ['जैव विविधता', 'ಜೀವವೈವಿಧ್ಯ'], 'Learn': ['सीखें', 'ಕಲಿಯಿರಿ'], 'My Impact': ['मेरा योगदान', 'ನನ್ನ ಕೊಡುಗೆ'],
  'Journal': ['डायरी', 'ದಿನಚರಿ'], 'Badges': ['बैज', 'ಬ್ಯಾಡ್ಜ್‌ಗಳು'], 'Help': ['सहायता', 'ಸಹಾಯ'], 'Alerts': ['सूचनाएँ', 'ಸೂಚನೆಗಳು'], 'Settings': ['सेटिंग्स', 'ಸೆಟ್ಟಿಂಗ್‌ಗಳು'],
  'Sign in': ['साइन इन करें', 'ಸೈನ್ ಇನ್'], 'Create account': ['खाता बनाएँ', 'ಖಾತೆ ತೆರೆಯಿರಿ'], 'Your name': ['आपका नाम', 'ನಿಮ್ಮ ಹೆಸರು'],
  'Email': ['ईमेल', 'ಇಮೇಲ್'], 'Password': ['पासवर्ड', 'ಪಾಸ್‌ವರ್ಡ್'], 'I am 18 or older': ['मेरी उम्र 18 या अधिक है', 'ನನ್ನ ವಯಸ್ಸು 18 ಅಥವಾ ಹೆಚ್ಚು'],
  'I already have an account': ['मेरा खाता पहले से है', 'ನನ್ನ ಖಾತೆ ಈಗಾಗಲೇ ಇದೆ'], 'Create a new account': ['नया खाता बनाएँ', 'ಹೊಸ ಖಾತೆ ತೆರೆಯಿರಿ'],
};

export const language = () => localStorage.getItem('gv-lang') ?? 'en';
export function setLanguage(code: string) {
  localStorage.setItem('gv-lang', code);
  document.documentElement.lang = code;
}
export function t(word: string) {
  const entry = WORDS[word] ?? MORE[word];
  return (language() === 'hi' ? entry?.[0] : language() === 'kn' ? entry?.[1] : undefined) ?? word;
}
