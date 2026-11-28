import axiosClient from './axiosClient';

export const authService = {
  sendRegisterOtp(payload) {
    return axiosClient.post('/auth/register/send-otp', payload);
  },

  register(payload) {
    return axiosClient.post('/auth/register', payload);
  },

  login(payload) {
    return axiosClient.post('/auth/login', payload);
  },

  forgotPassword(payload) {
    return axiosClient.post('/auth/forgot-password', payload);
  },

  resetPassword(payload) {
    return axiosClient.post('/auth/reset-password', payload);
  },
};
