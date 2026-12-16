import { useState } from 'react';
import { Activity, Mail, Lock, User, LogIn, UserPlus, AlertCircle, CheckCircle, ArrowLeft, Eye, EyeOff, Chrome } from 'lucide-react';
import { useAuth } from '../contexts/AuthContext';
import { Capacitor } from '@capacitor/core';
import { shouldShowGoogleSignIn } from '../utils/authProviders';
import { useUI } from '../contexts/UIContext';

type AuthMode = 'login' | 'register' | 'reset';

export default function LoginPage() {
 const { login, register, resetPassword, firebaseReady } = useAuth();
 const googleAvailable = shouldShowGoogleSignIn(Capacitor.isNativePlatform());
 const { t } = useUI();

 const [mode, setMode] = useState<AuthMode>('login');
 const [email, setEmail] = useState('');
 const [password, setPassword] = useState('');
 const [name, setName] = useState('');
 const [error, setError] = useState('');
 const [success, setSuccess] = useState('');
 const [loading, setLoading] = useState(false);
 const [showPassword, setShowPassword] = useState(false);
 const [rememberMe, setRememberMe] = useState(true);
 const [showSuccessAnimation, setShowSuccessAnimation] = useState(false);

 const handleSubmit = async (e: React.FormEvent) => {
 e.preventDefault();
 setError('');
 setSuccess('');
 setLoading(true);

 try {
 if (mode === 'login') {
 await login(email, password, rememberMe);
 setShowSuccessAnimation(true);
 } else if (mode === 'register') {
 if (!name.trim()) throw new Error('El nombre es obligatorio');
 await register(email, password, name.trim());
 setShowSuccessAnimation(true);
 }
 } catch (err: unknown) {
 const { code, message } = err as { code?: string; message?: string };
 const msg = code
 ? code === 'auth/user-not-found' || code === 'auth/invalid-credential' || code === 'auth/wrong-password'
 ? 'Correo o contraseña incorrectos'
 : code === 'auth/email-already-in-use'
 ? 'Este correo ya está registrado'
 : code === 'auth/weak-password'
 ? 'La contraseña debe tener al menos 6 caracteres'
 : code === 'auth/invalid-email'
 ? 'Correo electrónico inválido'
 : code === 'auth/too-many-requests'
 ? 'Demasiados intentos. Intenta de nuevo más tarde.'
 : code === 'auth/network-request-failed'
 ? 'Error de conexión. Verifica tu internet.'
 : message || 'Error de autenticación'
 : message || 'Error de autenticación';
 setError(msg);
 } finally {
 setLoading(false);
 }
 };

 const handleResetPassword = async () => {
 if (!email.trim()) {
 setError('Ingresa tu correo electrónico primero');
 return;
 }
 setError('');
 setSuccess('');
 setLoading(true);
 try {
 await resetPassword(email);
 setSuccess('Correo de recuperación enviado. Revisa tu bandeja de entrada.');
 } catch (err: unknown) {
 const { code } = err as { code?: string };
 const msg = code === 'auth/user-not-found'
 ? 'No hay cuenta asociada a este correo'
 : 'Error al enviar correo de recuperación';
 setError(msg);
 } finally {
 setLoading(false);
 }
 };

 return (
 <div className="min-h-screen bg-gradient-to-br from-gray-900 via-gray-800 to-slate-900 flex flex-col transition-colors duration-300">
 {/* ─── TOP BAR ─── */}
 <div className="px-4 sm:px-6 py-4 flex items-center justify-between">
 <div className="flex items-center gap-2.5">
 <div className="w-9 h-9 rounded-xl bg-gradient-to-br from-blue-600 to-indigo-600 flex items-center justify-center shadow-lg shadow-blue-900/50">
 <Activity className="w-5 h-5 text-white"/>
 </div>
 <h1 className="text-base font-extrabold text-white">Glucora</h1>
 </div>

 </div>

 {/* ─── MAIN CONTENT ─── */}
 <div className="flex-1 flex items-center justify-center px-4 py-8">
 <div className="w-full max-w-[420px]">
 {/* ─── BRANDING HERO ─── */}
 <div className="text-center mb-8">
 <div className="w-20 h-20 rounded-2xl bg-gradient-to-br from-blue-600 via-indigo-600 to-purple-700 flex items-center justify-center mx-auto mb-5 shadow-2xl shadow-blue-900/50">
 <Activity className="w-10 h-10 text-white"/>
 </div>
 <h2 className="text-2xl sm:text-3xl font-extrabold text-white leading-tight">
 {mode === 'login' ? t('login.welcomeTitle') : mode === 'register' ? t('login.registerTitle') : t('login.resetTitle')}
 </h2>
 <p className="text-sm text-gray-400 text-gray-400 mt-2 max-w-xs mx-auto">
 {mode === 'login' ? t('login.welcomeSubtitle') : mode === 'register' ? t('login.registerSubtitle') : t('login.resetSubtitle')}
 </p>
 </div>

 {/* ─── AUTH CARD ─── */}
 <div className="bg-gray-800 rounded-3xl p-6 sm:p-8 shadow-xl shadow-gray-200/50 shadow-black/20 border border-gray-700">
 {/* Error message */}
 {error && (
 <div className="p-3.5 rounded-2xl bg-red-900/30 border border-red-700 border-red-800 flex items-start gap-2.5 mb-5">
 <AlertCircle className="w-5 h-5 text-red-400 mt-0.5 flex-shrink-0"/>
 <p className="text-sm text-red-300">{error}</p>
 </div>
 )}

 {/* Success message */}
 {success && (
 <div className="p-3.5 rounded-2xl bg-green-900/30 border border-green-700 border-green-800 flex items-start gap-2.5 mb-5">
 <CheckCircle className="w-5 h-5 text-green-400 mt-0.5 flex-shrink-0"/>
 <p className="text-sm text-green-300">{success}</p>
 </div>
 )}

 {mode === 'reset' ? (
 /* ─── RESET PASSWORD ─── */
 <div className="space-y-5">
 <div>
 <label className="block text-sm font-semibold text-gray-300 mb-1.5 flex items-center gap-1.5">
 <Mail className="w-4 h-4"/> {t('login.email')}
 </label>
 <input
 type="email"
 value={email}
 onChange={e => setEmail(e.target.value)}
 placeholder="tu@correo.com"
 className="w-full px-4 py-3.5 rounded-2xl border border-gray-700 border-gray-600 bg-gray-700 text-white focus:border-blue-500 focus:ring-2 focus:ring-blue-500 outline-none transition-all"
 required
 />
 </div>

 <button
 type="button"
 onClick={handleResetPassword}
 disabled={loading}
 className="w-full flex items-center justify-center gap-2 bg-gradient-to-r from-blue-600 to-indigo-600 text-white py-3.5 px-6 rounded-2xl font-semibold hover:from-blue-700 hover:to-indigo-700 disabled:opacity-50 disabled:cursor-not-allowed transition-all duration-200 shadow-lg shadow-blue-900/50 active:scale-[0.98]"
 >
 {loading ? (
 <span className="animate-pulse">{t('login.sending')}</span>
 ) : (
 t('login.sendReset')
 )}
 </button>

 <button
 onClick={() => { setMode('login'); setError(''); setSuccess(''); }}
 className="w-full flex items-center justify-center gap-2 text-sm text-gray-400 hover:text-gray-300 hover:text-gray-200 transition-colors py-2"
 >
 <ArrowLeft className="w-4 h-4"/>
 {t('login.backToLogin')}
 </button>
 </div>
 ) : (
 /* ─── LOGIN / REGISTER FORM ─── */
 <form onSubmit={handleSubmit} className="space-y-4">
 {mode === 'register' && (
 <div>
 <label className="block text-sm font-semibold text-gray-300 mb-1.5 flex items-center gap-1.5">
 <User className="w-4 h-4"/> {t('login.name')}
 </label>
 <input
 type="text"
 value={name}
 onChange={e => setName(e.target.value)}
 placeholder={t('login.fullName')}
 className="w-full px-4 py-3.5 rounded-2xl border border-gray-700 border-gray-600 bg-gray-700 text-white focus:border-blue-500 focus:ring-2 focus:ring-blue-500 outline-none transition-all"
 required
 />
 </div>
 )}

 <div>
 <label className="block text-sm font-semibold text-gray-300 mb-1.5 flex items-center gap-1.5">
 <Mail className="w-4 h-4"/> {t('login.email')}
 </label>
 <input
 type="email"
 value={email}
 onChange={e => setEmail(e.target.value)}
 placeholder="tu@correo.com"
 className="w-full px-4 py-3.5 rounded-2xl border border-gray-700 border-gray-600 bg-gray-700 text-white focus:border-blue-500 focus:ring-2 focus:ring-blue-500 outline-none transition-all"
 required
 />
 </div>

 <div>
 <label className="block text-sm font-semibold text-gray-300 mb-1.5 flex items-center gap-1.5">
 <Lock className="w-4 h-4"/> {t('login.password')}
 </label>
 <div className="relative">
 <input
 type={showPassword ? 'text' : 'password'}
 value={password}
 onChange={e => setPassword(e.target.value)}
 placeholder={t('login.minChars')}
 minLength={6}
 className="w-full px-4 py-3.5 rounded-2xl border border-gray-700 border-gray-600 bg-gray-700 text-white focus:border-blue-500 focus:ring-2 focus:ring-blue-500 outline-none transition-all pr-12"
 required
 />
 <button
 type="button"
 onClick={() => setShowPassword(!showPassword)}
 aria-label={t('login.password')}
 className="absolute right-3 top-1/2 -translate-y-1/2 text-gray-400 hover:text-gray-400 hover:text-gray-300 transition-colors"
 >
 {showPassword ? <EyeOff className="w-5 h-5"/> : <Eye className="w-5 h-5"/>}
 </button>
 </div>
 </div>

 <button
 type="submit"
 disabled={loading}
 className="w-full flex items-center justify-center gap-2 bg-gradient-to-r from-blue-600 to-indigo-600 text-white py-3.5 px-6 rounded-2xl font-semibold hover:from-blue-700 hover:to-indigo-700 disabled:opacity-50 disabled:cursor-not-allowed transition-all duration-200 shadow-lg shadow-blue-900/50 active:scale-[0.98]"
 >
 {loading ? (
 <span className="animate-pulse">{t('login.processing')}</span>
 ) : mode === 'login' ? (
 <><LogIn className="w-5 h-5"/> {t('login.signIn')}</>
 ) : (
 <><UserPlus className="w-5 h-5"/> {t('login.signUp')}</>
 )}
 </button>

 {/* Remember Me + Forgot password */}
 {mode === 'login' && (
 <div className="flex items-center justify-between">
 <label className="flex items-center gap-2 cursor-pointer group">
 <input
 type="checkbox"
 checked={rememberMe}
 onChange={e => setRememberMe(e.target.checked)}
 className="w-4 h-4 rounded-lg border-gray-300 border-gray-600 text-blue-400 focus:ring-blue-400 cursor-pointer accent-blue-600"
 />
 <span className="text-sm text-gray-400 group-hover:text-gray-700 group-hover:text-gray-200 transition-colors">
 {t('login.remember')}
 </span>
 </label>
 <button
 type="button"
 onClick={() => { setMode('reset'); setError(''); setSuccess(''); }}
 className="text-sm text-gray-400 text-gray-400 hover:text-blue-400 hover:text-blue-400 transition-colors"
 >
 {t('login.forgot')}
 </button>
 </div>
 )}
 </form>
 )}

 {/* ─── MODE TOGGLE ─── */}
 {/* Google Sign-In + Demo */}
 {mode === 'login' && firebaseReady && (
 <div className="mt-5">
 <div className="relative mb-5">
 <div className="absolute inset-0 flex items-center">
 <div className="w-full border-t border-gray-700"/>
 </div>
 <div className="relative flex justify-center">
 <span className="px-3 text-xs text-gray-400 text-gray-400 bg-gray-800">
 {googleAvailable ? t('login.orContinue') : t('login.accessInApp') || 'Acceso en la app'}
 </span>
 </div>
 </div>
 {googleAvailable ? (
 <GoogleLoginButton />
 ) : (
 <p className="text-xs text-center text-gray-400 leading-relaxed">
 En la app Android iniciá sesión con tu correo y contraseña. El acceso con Google está disponible en la versión web.
 </p>
 )}
 </div>
 )}

 {mode !== 'reset' && (
 <div className="mt-6 pt-5 border-t border-gray-700 text-center">
 <p className="text-sm text-gray-400 text-gray-500">
 {mode === 'login' ? t('login.noAccount') : t('login.hasAccount')}{' '}
 <button
 onClick={() => { setMode(mode === 'login' ? 'register' : 'login'); setError(''); setSuccess(''); setName(''); setPassword(''); }}
 className="text-blue-400 font-semibold hover:underline"
 >
 {mode === 'login' ? t('login.registerFree') : t('login.signIn')}
 </button>
 </p>
 </div>
 )}
 </div>

 {/* ─── FOOTER ─── */}
 <p className="text-center text-xs text-gray-300 text-gray-400 mt-6">
 {t('login.footer')}
 </p>
 </div>
 </div>

 {/* ─── SUCCESS ANIMATION OVERLAY ─── */}
 {showSuccessAnimation && (
 <div className="fixed inset-0 z-[60] flex items-center justify-center bg-gradient-to-br from-blue-600/90 via-indigo-600/90 to-purple-700/90 backdrop-blur-md animate-[fadeIn_0.3s_ease-out]">
 <div className="text-center animate-[scaleIn_0.5s_ease-out]">
 <div className="w-24 h-24 rounded-3xl bg-white/10 backdrop-blur-md flex items-center justify-center mx-auto mb-6 shadow-2xl">
 <CheckCircle className="w-12 h-12 text-white animate-[bounceIn_0.6s_ease-out]"/>
 </div>
 <h2 className="text-3xl font-extrabold text-white mb-2">
 {t('login.welcome')}
 </h2>
 <p className="text-lg text-blue-200">
 {t('login.getReady')}
 </p>
 <div className="flex justify-center gap-1 mt-6">
 {[0, 1, 2].map(i => (
 <div
 key={i}
 className="w-2 h-2 rounded-full bg-gray-400 animate-bounce"
 style={{ animationDelay: `${i * 0.15}s` }}
 />
 ))}
 </div>
 </div>
 </div>
 )}
 {/* ─── DEMO MODE ─── */}
 {!firebaseReady && (
 <DemoModeCard />
 )}
 </div>
 );
}

// ─── Google Sign-In Button ───

function GoogleLoginButton() {
 const { t } = useUI();
 const { loginWithGoogle } = useAuth();
 const [loading, setLoading] = useState(false);
 const [error, setError] = useState('');

 const handleClick = async () => {
 setLoading(true);
 setError('');
 try {
 await loginWithGoogle();
 } catch (err: unknown) {
 const { code, message } = err as { code?: string; message?: string };
 if (code === 'auth/popup-closed-by-user') {
 // Usuario cerró el popup, no es error
 } else if (code === 'auth/unauthorized-domain') {
 setError('Dominio no autorizado. Agrega este dominio en Firebase Console > Authentication > Sign-in method.');
 } else {
 setError(message || 'Error al iniciar sesión con Google');
 }
 } finally {
 setLoading(false);
 }
 };

 return (
 <div className="space-y-2">
 <button
 onClick={handleClick}
 disabled={loading}
 className="w-full flex items-center justify-center gap-3 py-3 px-6 rounded-2xl border-2 border-gray-700 border-gray-600 text-gray-300 text-gray-100 font-semibold hover:bg-gray-700 disabled:opacity-50 disabled:cursor-not-allowed transition-all active:scale-[0.98]"
 >
 <Chrome className="w-5 h-5 text-blue-500"/>
 {loading ? t('common.syncing') : t('login.google')}
 </button>
 {error && (
 <p className="text-xs text-red-400 text-center">{error}</p>
 )}
 </div>
 );
}

// ─── Demo Mode ───

function DemoModeCard() {
 const { t } = useUI();
 const { loginAsDemo } = useAuth();
 const [loading, setLoading] = useState(false);

 const handleClick = async () => {
 setLoading(true);
 try {
 await loginAsDemo();
 } catch {
 // Demo login is local-only and does not throw in normal use; keep UI responsive.
 }
 setLoading(false);
 };

 return (
 <div className="bg-gray-800 rounded-2xl p-5 border border-dashed border-gray-700 border-gray-600">
 <p className="text-sm text-gray-400 mb-3">
 {t('login.demoTitle')}
 </p>
 <button
 onClick={handleClick}
 disabled={loading}
 className="w-full flex items-center justify-center gap-2 py-3 px-6 rounded-2xl bg-gradient-to-r from-gray-600 to-slate-600 text-white font-semibold hover:from-gray-700 hover:to-slate-700 disabled:opacity-50 disabled:cursor-not-allowed transition-all active:scale-[0.98] shadow-lg shadow-gray-900/50"
 >
 <Activity className="w-5 h-5"/>
 {loading ? t('common.loading') : t('login.demoButton')}
 </button>
 <p className="text-[10px] text-gray-400 text-gray-400 mt-2 text-center">
 {t('login.demoLocal')}
 </p>
 </div>
 );
}
