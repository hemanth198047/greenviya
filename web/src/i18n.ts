// Interface text in Hindi and Kannada. Server messages, content and values people enter stay as written.
import { MORE } from './words';

export const LANGUAGES = [['en', 'English'], ['hi', 'हिन्दी'], ['kn', 'ಕನ್ನಡ'], ['ta', 'தமிழ்'], ['te', 'తెలుగు']] as const;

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
// Tamil and Telugu cover navigation, sign-in and the daily screens only; the rest shows in English.
const SOUTH: Record<string, [ta: string, te: string]> = {
  "Home": ["முகப்பு", "హోమ్"],
  "My Garden": ["என் தோட்டம்", "నా తోట"],
  "Tasks": ["பணிகள்", "పనులు"],
  "Explore": ["தாவரங்களைத் தேடு", "మొక్కలు వెతకండి"],
  "Identify": ["அடையாளம் காண்", "గుర్తించండి"],
  "What to grow": ["என்ன வளர்க்கலாம்", "ఏమి పెంచాలి"],
  "Companion": ["துணைவர்", "సహాయకుడు"],
  "Community": ["சமூகம்", "సముదాయం"],
  "Projects": ["திட்டங்கள்", "ప్రాజెక్టులు"],
  "Organisations": ["அமைப்புகள்", "సంస్థలు"],
  "Market": ["சந்தை", "మార్కెట్"],
  "Places": ["இடங்கள்", "ప్రదేశాలు"],
  "Biodiversity": ["பல்லுயிர்", "జీవవైవిధ్యం"],
  "Learn": ["கற்றல்", "నేర్చుకోండి"],
  "My Impact": ["என் பங்களிப்பு", "నా ప్రభావం"],
  "Journal": ["குறிப்பேடு", "దినచర్య"],
  "Badges": ["பதக்கங்கள்", "బ్యాడ్జీలు"],
  "Help": ["உதவி", "సహాయం"],
  "Alerts": ["அறிவிப்புகள்", "హెచ్చరికలు"],
  "Settings": ["அமைப்புகள்", "సెట్టింగులు"],
  "Sign in": ["உள்நுழை", "సైన్ ఇన్"],
  "Create account": ["கணக்கை உருவாக்கு", "ఖాతా సృష్టించు"],
  "Your name": ["உங்கள் பெயர்", "మీ పేరు"],
  "Email": ["மின்னஞ்சல்", "ఇమెయిల్"],
  "Password": ["கடவுச்சொல்", "పాస్‌వర్డ్"],
  "I am 18 or older": ["எனக்கு 18 வயது அல்லது அதற்கு மேல்", "నా వయసు 18 లేదా అంతకంటే ఎక్కువ"],
  "I already have an account": ["எனக்கு ஏற்கனவே கணக்கு உள்ளது", "నాకు ఇప్పటికే ఖాతా ఉంది"],
  "Create a new account": ["புதிய கணக்கை உருவாக்கு", "కొత్త ఖాతా సృష్టించు"],
  "Password (at least 10 characters)": ["கடவுச்சொல் (குறைந்தது 10 எழுத்துகள்)", "పాస్‌వర్డ్ (కనీసం 10 అక్షరాలు)"],
  "Forgot your password?": ["கடவுச்சொல் மறந்துவிட்டதா?", "పాస్‌వర్డ్ మర్చిపోయారా?"],
  "Today": ["இன்று", "ఈ రోజు"],
  "Done": ["முடிந்தது", "పూర్తయింది"],
  "No plant care due.": ["தாவரப் பராமரிப்பு எதுவும் நிலுவையில் இல்லை.", "మొక్కల సంరక్షణ పనులు లేవు."],
  "My tasks": ["என் பணிகள்", "నా పనులు"],
  "New task for today": ["இன்றைய புதிய பணி", "ఈ రోజు కొత్త పని"],
  "Add task": ["பணி சேர்", "పని జోడించు"],
  "Plant encyclopedia": ["தாவரக் களஞ்சியம்", "మొక్కల విజ్ఞాన సర్వస్వం"],
  "Offline: showing the saved copy.": ["இணைப்பு இல்லை: சேமித்த நகல் காட்டப்படுகிறது.", "ఆఫ్‌లైన్: సేవ్ చేసిన ప్రతి చూపిస్తున్నాం."],
  "Saved on this phone; it will be sent later.": ["இந்தத் தொலைபேசியில் சேமிக்கப்பட்டது; பின்னர் அனுப்பப்படும்.", "ఈ ఫోన్‌లో సేవ్ అయింది; తర్వాత పంపబడుతుంది."],
  "More": ["மேலும்", "మరిన్ని"],
  "Sign out": ["வெளியேறு", "సైన్ అవుట్"],
  "Delete my account": ["என் கணக்கை நீக்கு", "నా ఖాతా తొలగించు"],
  "Privacy policy": ["தனியுரிமைக் கொள்கை", "గోప్యతా విధానం"],
  "Cancel": ["ரத்து செய்", "రద్దు చేయి"],
  "Language": ["மொழி", "భాష"],
  "Messages": ["செய்திகள்", "సందేశాలు"],
  "Send": ["அனுப்பு", "పంపండి"],
  "Search": ["தேடு", "వెతకండి"],
  "Save": ["சேமி", "సేవ్ చేయి"],
};

export function t(word: string) {
  const code = language();
  if (code === 'ta' || code === 'te') return SOUTH[word]?.[code === 'ta' ? 0 : 1] ?? word;
  const entry = WORDS[word] ?? MORE[word];
  return (language() === 'hi' ? entry?.[0] : language() === 'kn' ? entry?.[1] : undefined) ?? word;
}
