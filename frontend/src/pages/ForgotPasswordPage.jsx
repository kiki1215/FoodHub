import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import AuthBanner from '../components/auth/AuthBanner';
import { EyeIcon, EyeOffIcon } from '../components/common/Icons';
import { useToast } from '../hooks/useToast';
import { authService } from '../services/authService';
import { isValidEmail } from '../utils/formatters';

export default function ForgotPasswordPage() {
  const toast = useToast();
  const navigate = useNavigate();

  const [step, setStep] = useState(1); // 1: Nhập email, 2: Nhập OTP + mật khẩu mới
  const [email, setEmail] = useState('');
  const [otp, setOtp] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');

  const [showNewPassword, setShowNewPassword] = useState(false);
  const [showConfirmPassword, setShowConfirmPassword] = useState(false);
  const [cooldown, setCooldown] = useState(0);
  const [deliveryMode, setDeliveryMode] = useState('SMTP');
  const [expiresInMinutes, setExpiresInMinutes] = useState(10);

  const [errors, setErrors] = useState({});
  const [apiError, setApiError] = useState('');
  const [infoMessage, setInfoMessage] = useState('');
  const [submitting, setSubmitting] = useState(false);

  useEffect(() => {
    if (cooldown <= 0) return undefined;
    const timer = setInterval(() => {
      setCooldown((prev) => (prev > 1 ? prev - 1 : 0));
    }, 1000);
    return () => clearInterval(timer);
  }, [cooldown]);

  const validateEmailStep = () => {
    const nextErrors = {};
    if (!email.trim()) {
      nextErrors.email = 'Vui lòng nhập địa chỉ email';
    } else if (!isValidEmail(email)) {
      nextErrors.email = 'Email không đúng định dạng';
    }
    setErrors(nextErrors);
    return Object.keys(nextErrors).length === 0;
  };

  const validateResetStep = () => {
    const nextErrors = {};
    if (!otp.trim()) {
      nextErrors.otp = 'Vui lòng nhập mã xác nhận OTP';
    } else if (!/^\d{6}$/.test(otp.trim())) {
      nextErrors.otp = 'Mã xác nhận OTP phải gồm đúng 6 chữ số';
    }

    if (!newPassword) {
      nextErrors.newPassword = 'Vui lòng nhập mật khẩu mới';
    } else if (newPassword.length < 6) {
      nextErrors.newPassword = 'Mật khẩu mới phải có ít nhất 6 ký tự';
    }

    if (!confirmPassword) {
      nextErrors.confirmPassword = 'Vui lòng xác nhận lại mật khẩu mới';
    } else if (newPassword !== confirmPassword) {
      nextErrors.confirmPassword = 'Mật khẩu xác nhận không khớp';
    }

    setErrors(nextErrors);
    return Object.keys(nextErrors).length === 0;
  };

  const handleRequestOtp = async (e) => {
    if (e) e.preventDefault();
    if (!validateEmailStep()) return;

    setSubmitting(true);
    setApiError('');
    try {
      const res = await authService.forgotPassword({ email: email.trim() });
      const data = res?.data || {};
      setDeliveryMode(data.deliveryMode || 'SMTP');
      setExpiresInMinutes(data.expiresInMinutes || 10);
      setInfoMessage(
        res?.message ||
          'Mã xác nhận OTP đã được gửi tới email của bạn. Vui lòng kiểm tra hộp thư.'
      );
      setStep(2);
      setCooldown(60);
      toast.success('Đã gửi mã xác nhận OTP tới email của bạn!');
    } catch (err) {
      if (err?.fieldErrors) {
        setErrors((prev) => ({ ...prev, ...err.fieldErrors }));
      }
      setApiError(err?.message || 'Không thể gửi mã xác nhận. Vui lòng thử lại.');
    } finally {
      setSubmitting(false);
    }
  };

  const handleResetPassword = async (e) => {
    e.preventDefault();
    if (!validateResetStep()) return;

    setSubmitting(true);
    setApiError('');
    try {
      const res = await authService.resetPassword({
        email: email.trim(),
        otp: otp.trim(),
        newPassword,
      });
      toast.success(res?.message || 'Đặt lại mật khẩu thành công! Vui lòng đăng nhập.');
      navigate('/login', { replace: true, state: { email: email.trim() } });
    } catch (err) {
      if (err?.fieldErrors) {
        setErrors((prev) => ({ ...prev, ...err.fieldErrors }));
      }
      setApiError(err?.message || 'Đặt lại mật khẩu thất bại. Vui lòng kiểm tra lại mã OTP.');
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <section className="px-4 py-10 sm:px-6 lg:py-14">
      <div className="mx-auto grid max-w-4xl overflow-hidden rounded-3xl bg-white shadow-card md:grid-cols-12">
        <div className="md:col-span-5">
          <AuthBanner
            titleLine1="Khôi phục tài khoản"
            titleLine2="FOODHUB"
            subtitle="Nhận mã xác nhận qua email nhanh chóng và an toàn."
          />
        </div>

        <div className="flex flex-col justify-center p-7 sm:p-10 md:col-span-7">
          <div className="flex items-center gap-2 text-xs font-semibold uppercase tracking-wider text-[#F47721]">
            <span className="inline-flex h-6 w-6 items-center justify-center rounded-full bg-[#FFF0E5]">
              {step}
            </span>
            <span>Bước {step}/2 &bull; {step === 1 ? 'Xác nhận Email' : 'Đặt lại mật khẩu'}</span>
          </div>

          <h1 className="mt-2 text-2xl font-extrabold uppercase tracking-tight text-[#262626] sm:text-3xl">
            QUÊN MẬT KHẨU
          </h1>
          {step === 1 && (
            <p className="mt-1.5 text-sm text-gray-500">
              Nhập địa chỉ email đã đăng ký để nhận mã xác nhận OTP gồm 6 chữ số.
            </p>
          )}

          {apiError && (
            <div className="mt-4 rounded-xl border border-red-200 bg-red-50 px-4 py-3 text-sm font-medium text-red-700">
              {apiError}
            </div>
          )}

          {step === 1 ? (
            <form onSubmit={handleRequestOtp} noValidate className="mt-6 space-y-4">
              <div>
                <label htmlFor="forgot-email" className="mb-1.5 block text-sm font-semibold text-[#262626]">
                  Email tài khoản
                </label>
                <input
                  id="forgot-email"
                  name="email"
                  type="email"
                  autoComplete="email"
                  value={email}
                  onChange={(e) => {
                    setEmail(e.target.value);
                    setErrors({});
                    setApiError('');
                  }}
                  placeholder="Nhập email đã đăng ký..."
                  className={`fh-input ${errors.email ? 'border-red-400 focus:border-red-500' : ''}`}
                />
                {errors.email && <p className="mt-1 text-xs font-medium text-red-600">{errors.email}</p>}
              </div>

              <button
                type="submit"
                disabled={submitting}
                className="fh-btn-primary mt-2 w-full py-3.5 uppercase"
              >
                {submitting ? 'Đang gửi mã xác nhận...' : 'GỬI MÃ XÁC NHẬN '}
              </button>
            </form>
          ) : (
            <form onSubmit={handleResetPassword} noValidate className="mt-5 space-y-4">
              <div>
                <div className="mb-1.5 flex items-center justify-between">
                  <label htmlFor="otp" className="block text-sm font-semibold text-[#262626]">
                    Mã xác nhận OTP (6 chữ số)
                  </label>
                  <button
                    type="button"
                    onClick={() => {
                      setStep(1);
                      setOtp('');
                      setApiError('');
                      setInfoMessage('');
                      setErrors({});
                    }}
                    className="text-xs font-semibold text-gray-500 transition hover:text-[#F47721] hover:underline"
                  >
                    Đổi email
                  </button>
                </div>
                <input
                  id="otp"
                  name="otp"
                  type="text"
                  inputMode="numeric"
                  maxLength={6}
                  autoComplete="one-time-code"
                  value={otp}
                  onChange={(e) => {
                    const digitsOnly = e.target.value.replace(/\D/g, '').slice(0, 6);
                    setOtp(digitsOnly);
                    setErrors((prev) => ({ ...prev, otp: '' }));
                    setApiError('');
                  }}
                  placeholder="000000"
                  className={`fh-input text-center text-xl font-bold tracking-[0.5em] ${
                    errors.otp ? 'border-red-400 focus:border-red-500' : ''
                  }`}
                />
                {errors.otp && <p className="mt-1 text-xs font-medium text-red-600">{errors.otp}</p>}

                <div className="mt-2 flex items-center justify-between text-xs text-gray-500">
                  <span/>
                  <button
                    type="button"
                    disabled={cooldown > 0 || submitting}
                    onClick={() => handleRequestOtp()}
                    className={`font-semibold ${
                      cooldown > 0 || submitting
                        ? 'cursor-not-allowed text-gray-400'
                        : 'text-[#F47721] hover:underline'
                    }`}
                  >
                    {cooldown > 0 ? `Gửi lại sau ${cooldown}s` : 'Gửi lại mã OTP'}
                  </button>
                </div>
              </div>

              <div>
                <label
                  htmlFor="newPassword"
                  className="mb-1.5 block text-sm font-semibold text-[#262626]"
                >
                  Mật khẩu mới
                </label>
                <div className="relative">
                  <input
                    id="newPassword"
                    name="newPassword"
                    type={showNewPassword ? 'text' : 'password'}
                    autoComplete="new-password"
                    value={newPassword}
                    onChange={(e) => {
                      setNewPassword(e.target.value);
                      setErrors((prev) => ({ ...prev, newPassword: '' }));
                      setApiError('');
                    }}
                    placeholder="Tối thiểu 6 ký tự..."
                    className={`fh-input pr-11 ${
                      errors.newPassword ? 'border-red-400 focus:border-red-500' : ''
                    }`}
                  />
                  <button
                    type="button"
                    onClick={() => setShowNewPassword((prev) => !prev)}
                    aria-label={showNewPassword ? 'Ẩn mật khẩu' : 'Hiện mật khẩu'}
                    className="absolute right-3.5 top-1/2 -translate-y-1/2 text-gray-500 transition hover:text-[#F47721]"
                  >
                    {showNewPassword ? <EyeOffIcon /> : <EyeIcon />}
                  </button>
                </div>
                {errors.newPassword && (
                  <p className="mt-1 text-xs font-medium text-red-600">{errors.newPassword}</p>
                )}
              </div>

              <div>
                <label
                  htmlFor="confirmPassword"
                  className="mb-1.5 block text-sm font-semibold text-[#262626]"
                >
                  Xác nhận mật khẩu mới
                </label>
                <div className="relative">
                  <input
                    id="confirmPassword"
                    name="confirmPassword"
                    type={showConfirmPassword ? 'text' : 'password'}
                    autoComplete="new-password"
                    value={confirmPassword}
                    onChange={(e) => {
                      setConfirmPassword(e.target.value);
                      setErrors((prev) => ({ ...prev, confirmPassword: '' }));
                      setApiError('');
                    }}
                    placeholder="Nhập lại mật khẩu mới..."
                    className={`fh-input pr-11 ${
                      errors.confirmPassword ? 'border-red-400 focus:border-red-500' : ''
                    }`}
                  />
                  <button
                    type="button"
                    onClick={() => setShowConfirmPassword((prev) => !prev)}
                    aria-label={showConfirmPassword ? 'Ẩn mật khẩu' : 'Hiện mật khẩu'}
                    className="absolute right-3.5 top-1/2 -translate-y-1/2 text-gray-500 transition hover:text-[#F47721]"
                  >
                    {showConfirmPassword ? <EyeOffIcon /> : <EyeIcon />}
                  </button>
                </div>
                {errors.confirmPassword && (
                  <p className="mt-1 text-xs font-medium text-red-600">{errors.confirmPassword}</p>
                )}
              </div>

              <button
                type="submit"
                disabled={submitting}
                className="fh-btn-primary mt-2 w-full py-3.5 uppercase"
              >
                {submitting ? 'Đang cập nhật mật khẩu...' : 'XÁC NHẬN ĐẶT LẠI MẬT KHẨU'}
              </button>
            </form>
          )}

          <p className="mt-6 text-center text-sm text-gray-600">
            Đã nhớ lại mật khẩu?{' '}
            <Link to="/login" className="font-bold text-[#F47721] transition hover:underline">
              Quay lại đăng nhập
            </Link>
          </p>
        </div>
      </div>
    </section>
  );
}
