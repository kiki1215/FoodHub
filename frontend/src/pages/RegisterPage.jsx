import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import AuthBanner from '../components/auth/AuthBanner';
import { EyeIcon, EyeOffIcon } from '../components/common/Icons';
import { useAuth } from '../hooks/useAuth';
import { useToast } from '../hooks/useToast';
import { authService } from '../services/authService';
import { isValidEmail, isValidVietnamPhone } from '../utils/formatters';

export default function RegisterPage() {
  const { register } = useAuth();
  const toast = useToast();
  const navigate = useNavigate();

  const [step, setStep] = useState(1); // 1: Nhập thông tin, 2: Xác minh OTP email
  const [form, setForm] = useState({
    fullName: '',
    phone: '',
    email: '',
    address: '',
    password: '',
    confirmPassword: '',
  });
  const [otp, setOtp] = useState('');
  const [cooldown, setCooldown] = useState(0);
  const [deliveryMode, setDeliveryMode] = useState('SMTP');
  const [expiresInMinutes, setExpiresInMinutes] = useState(10);
  const [infoMessage, setInfoMessage] = useState('');

  const [showPassword, setShowPassword] = useState(false);
  const [showConfirm, setShowConfirm] = useState(false);
  const [errors, setErrors] = useState({});
  const [apiError, setApiError] = useState('');
  const [submitting, setSubmitting] = useState(false);

  useEffect(() => {
    if (cooldown <= 0) return undefined;
    const timer = setInterval(() => {
      setCooldown((prev) => (prev > 1 ? prev - 1 : 0));
    }, 1000);
    return () => clearInterval(timer);
  }, [cooldown]);

  const validate = () => {
    const next = {};
    if (!form.fullName.trim() || form.fullName.trim().length < 2) {
      next.fullName = 'Họ và tên phải từ 2 ký tự trở lên';
    }
    if (!form.phone.trim()) {
      next.phone = 'Số điện thoại không được để trống';
    } else if (!isValidVietnamPhone(form.phone)) {
      next.phone = 'SĐT không đúng định dạng Việt Nam (VD: 0912345678)';
    }
    if (!form.email.trim()) {
      next.email = 'Email không được để trống';
    } else if (!isValidEmail(form.email)) {
      next.email = 'Email không đúng định dạng';
    }
    if (!form.password || form.password.length < 6) {
      next.password = 'Mật khẩu phải từ 6 ký tự trở lên';
    }
    if (!form.confirmPassword) {
      next.confirmPassword = 'Vui lòng xác nhận lại mật khẩu';
    } else if (form.confirmPassword !== form.password) {
      next.confirmPassword = 'Mật khẩu xác nhận không khớp';
    }
    setErrors(next);
    return Object.keys(next).length === 0;
  };

  const handleChange = (e) => {
    const { name, value } = e.target;
    setForm((prev) => ({ ...prev, [name]: value }));
    setErrors((prev) => ({ ...prev, [name]: '' }));
    setApiError('');
  };

  const handleSendOtp = async (e) => {
    if (e) e.preventDefault();
    if (step === 1 && !validate()) return;

    setSubmitting(true);
    setApiError('');
    try {
      const res = await authService.sendRegisterOtp({
        email: form.email.trim(),
        fullName: form.fullName.trim(),
      });
      const data = res?.data || {};
      setDeliveryMode(data.deliveryMode || 'SMTP');
      setExpiresInMinutes(data.expiresInMinutes || 10);
      setInfoMessage(
        res?.message ||
          'Mã xác minh email đã được gửi tới hộp thư của bạn. Vui lòng kiểm tra.'
      );
      setStep(2);
      setCooldown(60);
      toast.success('Đã gửi mã xác minh OTP tới email của bạn!');
    } catch (err) {
      if (err?.fieldErrors) {
        setErrors((prev) => ({ ...prev, ...err.fieldErrors }));
      }
      setApiError(err?.message || 'Không thể gửi mã xác minh email.');
    } finally {
      setSubmitting(false);
    }
  };

  const handleVerifyAndRegister = async (e) => {
    e.preventDefault();
    if (!otp.trim()) {
      setErrors({ otp: 'Vui lòng nhập mã xác minh OTP' });
      return;
    }
    if (!/^\d{6}$/.test(otp.trim())) {
      setErrors({ otp: 'Mã xác minh OTP phải gồm đúng 6 chữ số' });
      return;
    }

    setSubmitting(true);
    setApiError('');
    try {
      await register({
        fullName: form.fullName.trim(),
        phone: form.phone.trim(),
        email: form.email.trim(),
        address: form.address.trim() || null,
        password: form.password,
        otp: otp.trim(),
      });
      toast.success('Xác minh email & đăng ký tài khoản thành công! Vui lòng đăng nhập.');
      navigate('/login', { replace: true, state: { email: form.email.trim() } });
    } catch (err) {
      if (err?.fieldErrors) {
        setErrors((prev) => ({ ...prev, ...err.fieldErrors }));
      }
      setApiError(err?.message || 'Đăng ký tài khoản thất bại.');
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <section className="px-4 py-10 sm:px-6 lg:py-14">
      <div className="mx-auto grid max-w-5xl overflow-hidden rounded-3xl bg-white shadow-card md:grid-cols-12">
        {/* Cột trái bám sát register.png */}
        <div className="md:col-span-5">
          <AuthBanner
            titleLine1="Tham gia cùng"
            titleLine2="FOODHUB"
            subtitle="Gợi ý món ngon chuẩn gu bằng AI"
          />
        </div>

        {/* Cột phải Form Đăng ký 2 bước */}
        <div className="flex flex-col justify-center p-7 sm:p-10 md:col-span-7">
          <div className="flex items-center gap-2 text-xs font-semibold uppercase tracking-wider text-[#F47721]">
            <span className="inline-flex h-6 w-6 items-center justify-center rounded-full bg-[#FFF0E5]">
              {step}
            </span>
            <span>Bước {step}/2 &bull; {step === 1 ? 'Thông tin tài khoản' : 'Xác minh Email'}</span>
          </div>

          <h1 className="mt-2 text-2xl font-extrabold uppercase tracking-tight text-[#262626] sm:text-3xl">
            {step === 1 ? 'ĐĂNG KÝ' : 'XÁC MINH EMAIL'}
          </h1>
          {step === 1 && (
            <p className="mt-1.5 text-sm text-gray-500">
              Đăng ký tài khoản để khám phá thế giới ẩm thực
            </p>
          )}

          {apiError && (
            <div className="mt-4 rounded-xl border border-red-200 bg-red-50 px-4 py-3 text-sm font-medium text-red-700">
              {apiError}
            </div>
          )}

          {step === 1 ? (
            <form onSubmit={handleSendOtp} noValidate className="mt-6 space-y-4">
              <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
                <div>
                  <label className="mb-1.5 block text-sm font-semibold text-[#262626]">
                    Họ và tên
                  </label>
                  <input
                    name="fullName"
                    type="text"
                    value={form.fullName}
                    onChange={handleChange}
                    placeholder="Nhập họ và tên..."
                    className={`fh-input ${errors.fullName ? 'border-red-400' : ''}`}
                  />
                  {errors.fullName && (
                    <p className="mt-1 text-xs font-medium text-red-600">{errors.fullName}</p>
                  )}
                </div>

                <div>
                  <label className="mb-1.5 block text-sm font-semibold text-[#262626]">
                    Số điện thoại
                  </label>
                  <input
                    name="phone"
                    type="tel"
                    value={form.phone}
                    onChange={handleChange}
                    placeholder="Nhập số điện thoại..."
                    className={`fh-input ${errors.phone ? 'border-red-400' : ''}`}
                  />
                  {errors.phone && (
                    <p className="mt-1 text-xs font-medium text-red-600">{errors.phone}</p>
                  )}
                </div>

                <div>
                  <label className="mb-1.5 block text-sm font-semibold text-[#262626]">Email</label>
                  <input
                    name="email"
                    type="email"
                    value={form.email}
                    onChange={handleChange}
                    placeholder="Nhập email..."
                    className={`fh-input ${errors.email ? 'border-red-400' : ''}`}
                  />
                  {errors.email && (
                    <p className="mt-1 text-xs font-medium text-red-600">{errors.email}</p>
                  )}
                </div>

                <div>
                  <label className="mb-1.5 block text-sm font-semibold text-[#262626]">
                    Địa chỉ
                  </label>
                  <input
                    name="address"
                    type="text"
                    value={form.address}
                    onChange={handleChange}
                    placeholder="Nhập địa chỉ..."
                    className="fh-input"
                  />
                </div>

                <div>
                  <label className="mb-1.5 block text-sm font-semibold text-[#262626]">
                    Mật khẩu
                  </label>
                  <div className="relative">
                    <input
                      name="password"
                      type={showPassword ? 'text' : 'password'}
                      value={form.password}
                      onChange={handleChange}
                      placeholder="••••••••"
                      className={`fh-input pr-10 ${errors.password ? 'border-red-400' : ''}`}
                    />
                    <button
                      type="button"
                      onClick={() => setShowPassword((prev) => !prev)}
                      className="absolute right-3 top-1/2 -translate-y-1/2 text-gray-500 hover:text-[#F47721]"
                    >
                      {showPassword ? <EyeOffIcon /> : <EyeIcon />}
                    </button>
                  </div>
                  {errors.password && (
                    <p className="mt-1 text-xs font-medium text-red-600">{errors.password}</p>
                  )}
                </div>

                <div>
                  <label className="mb-1.5 block text-sm font-semibold text-[#262626]">
                    Xác nhận mật khẩu
                  </label>
                  <div className="relative">
                    <input
                      name="confirmPassword"
                      type={showConfirm ? 'text' : 'password'}
                      value={form.confirmPassword}
                      onChange={handleChange}
                      placeholder="••••••••"
                      className={`fh-input pr-10 ${errors.confirmPassword ? 'border-red-400' : ''}`}
                    />
                    <button
                      type="button"
                      onClick={() => setShowConfirm((prev) => !prev)}
                      className="absolute right-3 top-1/2 -translate-y-1/2 text-gray-500 hover:text-[#F47721]"
                    >
                      {showConfirm ? <EyeOffIcon /> : <EyeIcon />}
                    </button>
                  </div>
                  {errors.confirmPassword && (
                    <p className="mt-1 text-xs font-medium text-red-600">{errors.confirmPassword}</p>
                  )}
                </div>
              </div>

              <button
                type="submit"
                disabled={submitting}
                className="fh-btn-primary mt-2 w-full py-3.5 uppercase"
              >
                {submitting ? 'Đang gửi mã xác minh...' : 'Đăng kí'}
              </button>
            </form>
          ) : (
            <form onSubmit={handleVerifyAndRegister} noValidate className="mt-6 space-y-5">
              <div>
                <div className="mb-1.5 flex items-center justify-between">
                  <label htmlFor="register-otp" className="block text-sm font-semibold text-[#262626]">
                    Mã xác minh OTP (6 chữ số)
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
                    Quay lại sửa thông tin
                  </button>
                </div>

                <input
                  id="register-otp"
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
                  className={`fh-input text-center text-2xl font-bold tracking-[0.5em] ${
                    errors.otp ? 'border-red-400 focus:border-red-500' : ''
                  }`}
                />
                {errors.otp && (
                  <p className="mt-1 text-xs font-medium text-red-600">{errors.otp}</p>
                )}

                <div className="mt-2.5 flex items-center justify-between text-xs text-gray-500">
                  <span>Chưa nhận được email?</span>
                  <button
                    type="button"
                    disabled={cooldown > 0 || submitting}
                    onClick={() => handleSendOtp()}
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

              <button
                type="submit"
                disabled={submitting}
                className="fh-btn-primary w-full py-3.5 uppercase"
              >
                {submitting ? 'Đang tạo tài khoản...' : 'XÁC MINH EMAIL'}
              </button>
            </form>
          )}

          <p className="mt-6 text-center text-sm text-gray-600">
            Đã có tài khoản?{' '}
            <Link to="/login" className="font-bold text-[#F47721] transition hover:underline">
              Đăng nhập ngay
            </Link>
          </p>
        </div>
      </div>
    </section>
  );
}
