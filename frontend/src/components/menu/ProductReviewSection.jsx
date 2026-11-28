import { useCallback, useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '../../hooks/useAuth';
import { useToast } from '../../hooks/useToast';
import { menuService } from '../../services/menuService';
import { resolveImageUrl } from '../../utils/formatters';
import { TrashIcon } from '../common/Icons';

const STAR_LABELS = {
  1: 'Rất tệ',
  2: 'Không hài lòng',
  3: 'Bình thường',
  4: 'Ngon, đáng thử',
  5: 'Tuyệt vời!',
};

function StarRow({ value, size = 'h-4 w-4' }) {
  return (
    <span className="inline-flex items-center gap-0.5" aria-label={`${value} trên 5 sao`}>
      {[1, 2, 3, 4, 5].map((star) => (
        <svg
          key={star}
          className={`${size} ${star <= Math.round(value) ? 'text-amber-400' : 'text-gray-200'}`}
          viewBox="0 0 20 20"
          fill="currentColor"
        >
          <path d="M9.049 2.927c.3-.921 1.603-.921 1.902 0l1.286 3.957a1 1 0 00.95.69h4.162c.969 0 1.371 1.24.588 1.81l-3.367 2.447a1 1 0 00-.364 1.118l1.287 3.957c.3.921-.755 1.688-1.54 1.118l-3.367-2.447a1 1 0 00-1.176 0l-3.367 2.447c-.784.57-1.838-.197-1.539-1.118l1.287-3.957a1 1 0 00-.364-1.118L2.063 9.384c-.783-.57-.38-1.81.588-1.81h4.162a1 1 0 00.95-.69l1.286-3.957z" />
        </svg>
      ))}
    </span>
  );
}

function formatReviewDate(dateStr) {
  if (!dateStr) return '';
  try {
    const d = new Date(dateStr);
    if (Number.isNaN(d.getTime())) return '';
    return d.toLocaleString('vi-VN', {
      hour: '2-digit',
      minute: '2-digit',
      day: '2-digit',
      month: '2-digit',
      year: 'numeric',
    });
  } catch {
    return '';
  }
}

export default function ProductReviewSection({ productId, onSummaryChange }) {
  const { user, isAuthenticated, isAdmin } = useAuth();
  const toast = useToast();

  const [summary, setSummary] = useState({
    averageRating: 0,
    totalReviews: 0,
    ratingCounts: { 5: 0, 4: 0, 3: 0, 2: 0, 1: 0 },
    reviews: [],
  });
  const [loading, setLoading] = useState(true);
  const [filterStar, setFilterStar] = useState(0); // 0 = Tất cả

  const [rating, setRating] = useState(5);
  const [hoverRating, setHoverRating] = useState(0);
  const [comment, setComment] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [deletingId, setDeletingId] = useState(null);

  const loadReviews = useCallback(async () => {
    if (!productId) return;
    setLoading(true);
    try {
      const res = await menuService.getProductReviews(productId);
      const data = res?.data;
      if (data) {
        setSummary(data);
        onSummaryChange?.(data);
      }
    } catch {
      // Giữ trạng thái mặc định nếu chưa tải được
    } finally {
      setLoading(false);
    }
  }, [productId, onSummaryChange]);

  useEffect(() => {
    setFilterStar(0);
    loadReviews();
  }, [loadReviews]);

  const myExistingReview = useMemo(() => {
    if (!isAuthenticated || !user?.id) return null;
    return (summary.reviews || []).find((r) => Number(r.userId) === Number(user.id)) || null;
  }, [summary.reviews, isAuthenticated, user?.id]);

  // Điền sẵn đánh giá cũ của chính người dùng để tiện chỉnh sửa
  useEffect(() => {
    if (myExistingReview) {
      setRating(myExistingReview.rating || 5);
      setComment(myExistingReview.comment || '');
    } else {
      setRating(5);
      setComment('');
    }
  }, [myExistingReview?.id, productId]);

  const filteredReviews = useMemo(() => {
    const list = summary.reviews || [];
    if (!filterStar) return list;
    return list.filter((r) => Number(r.rating) === filterStar);
  }, [summary.reviews, filterStar]);

  const handleSubmit = async (e) => {
    e.preventDefault();
    const trimmed = comment.trim();
    if (!trimmed || trimmed.length < 2) {
      toast.error('Vui lòng nhập bình luận tối thiểu 2 ký tự.');
      return;
    }

    setSubmitting(true);
    try {
      const res = await menuService.submitProductReview(productId, {
        rating,
        comment: trimmed,
        userName: user?.fullName || 'Khách hàng FOODHUB',
        userAvatar: user?.avatarUrl || null,
      });
      if (res?.data) {
        setSummary(res.data);
        onSummaryChange?.(res.data);
      }
      toast.success(
        myExistingReview ? 'Đã cập nhật đánh giá của bạn!' : 'Cảm ơn bạn đã đánh giá món ăn!'
      );
    } catch (err) {
      toast.error(err?.message || 'Không thể gửi đánh giá lúc này.');
    } finally {
      setSubmitting(false);
    }
  };

  const handleDelete = async (reviewId) => {
    setDeletingId(reviewId);
    try {
      const res = await menuService.deleteProductReview(productId, reviewId);
      if (res?.data) {
        setSummary(res.data);
        onSummaryChange?.(res.data);
      }
      toast.success('Đã xóa đánh giá.');
    } catch (err) {
      toast.error(err?.message || 'Không thể xóa đánh giá này.');
    } finally {
      setDeletingId(null);
    }
  };

  const activeStar = hoverRating || rating;
  const totalReviews = Number(summary.totalReviews || 0);
  const avgRating = Number(summary.averageRating || 0);

  return (
    <section
      id="product-reviews"
      className="mt-10 rounded-3xl border border-[#F4E5D7] bg-white p-5 shadow-card sm:p-7"
    >
      <div className="flex flex-wrap items-center justify-between gap-2 border-b border-[#F4E5D7]/80 pb-4">
        <h2 className="text-lg font-extrabold uppercase tracking-tight text-[#262626] sm:text-xl">
          ĐÁNH GIÁ & BÌNH LUẬN ({totalReviews})
        </h2>
        {totalReviews > 0 && (
          <div className="flex items-center gap-2 text-sm font-bold text-amber-500">
            <StarRow value={avgRating} size="h-4 w-4" />
            <span>{avgRating.toFixed(1)} / 5</span>
          </div>
        )}
      </div>

      {/* Tổng quan điểm sao & phân bố 5 -> 1 sao */}
      <div className="mt-5 grid grid-cols-1 gap-6 rounded-2xl bg-[#FFF8F0] p-4 sm:grid-cols-12 sm:p-5">
        <div className="flex flex-col items-center justify-center border-b border-[#F4E5D7] pb-4 text-center sm:col-span-4 sm:border-b-0 sm:border-r sm:pb-0 sm:pr-4">
          <div className="text-4xl font-extrabold text-[#F47721]">
            {totalReviews > 0 ? avgRating.toFixed(1) : '0.0'}
            <span className="text-lg font-bold text-gray-400"> / 5</span>
          </div>
          <div className="mt-1.5">
            <StarRow value={avgRating} size="h-5 w-5" />
          </div>
          <p className="mt-1.5 text-xs font-semibold text-gray-500">
            {totalReviews > 0 ? `Dựa trên ${totalReviews} lượt đánh giá` : 'Chưa có đánh giá nào'}
          </p>
        </div>

        <div className="flex flex-col justify-center gap-2 sm:col-span-8">
          {[5, 4, 3, 2, 1].map((star) => {
            const count = Number(summary.ratingCounts?.[star] || summary.ratingCounts?.[String(star)] || 0);
            const pct = totalReviews > 0 ? Math.round((count / totalReviews) * 100) : 0;
            return (
              <button
                key={star}
                type="button"
                onClick={() => setFilterStar((prev) => (prev === star ? 0 : star))}
                className={`group flex items-center gap-2.5 rounded-lg px-2 py-0.5 text-xs transition ${
                  filterStar === star ? 'bg-[#F47721]/10' : 'hover:bg-white/70'
                }`}
              >
                <span className="w-11 shrink-0 text-left font-bold text-[#262626]">{star} ★</span>
                <div className="h-2.5 flex-1 overflow-hidden rounded-full bg-white">
                  <div
                    className="h-full rounded-full bg-[#F47721] transition-all duration-300"
                    style={{ width: `${pct}%` }}
                  />
                </div>
                <span className="w-9 shrink-0 text-right font-semibold text-gray-500">
                  {count}
                </span>
              </button>
            );
          })}
        </div>
      </div>

      {/* Form viết / cập nhật đánh giá */}
      <div className="mt-6 rounded-2xl border border-[#F4E5D7] bg-[#FFFCF9] p-4 sm:p-5">
        {!isAuthenticated ? (
          <div className="flex flex-col items-start justify-between gap-3 sm:flex-row sm:items-center">
            <div>
              <p className="text-sm font-bold text-[#262626]">
                Bạn đã thưởng thức món ăn này chưa?
              </p>
              <p className="mt-0.5 text-xs text-gray-500">
                Đăng nhập tài khoản FOODHUB để chấm sao và chia sẻ cảm nhận của bạn nhé.
              </p>
            </div>
            <Link
              to="/login"
              state={{ from: { pathname: `/products/${productId}` } }}
              className="fh-btn-primary shrink-0 px-4 py-2 text-xs uppercase"
            >
              Đăng nhập để đánh giá
            </Link>
          </div>
        ) : (
          <form onSubmit={handleSubmit} className="space-y-3.5">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <p className="text-sm font-bold text-[#262626]">
                {myExistingReview ? 'Chỉnh sửa đánh giá của bạn' : 'Viết đánh giá của bạn'}
              </p>
              <span className="rounded-full bg-[#FFF0E5] px-2.5 py-0.5 text-xs font-bold text-[#F47721]">
                {STAR_LABELS[activeStar]}
              </span>
            </div>

            {/* Chọn sao tương tác */}
            <div className="flex items-center gap-1.5">
              {[1, 2, 3, 4, 5].map((star) => (
                <button
                  key={star}
                  type="button"
                  onMouseEnter={() => setHoverRating(star)}
                  onMouseLeave={() => setHoverRating(0)}
                  onClick={() => setRating(star)}
                  aria-label={`Chọn ${star} sao`}
                  className="rounded-lg p-1 transition hover:scale-110 focus:outline-none"
                >
                  <svg
                    className={`h-7 w-7 transition ${
                      star <= activeStar ? 'text-amber-400' : 'text-gray-300'
                    }`}
                    viewBox="0 0 20 20"
                    fill="currentColor"
                  >
                    <path d="M9.049 2.927c.3-.921 1.603-.921 1.902 0l1.286 3.957a1 1 0 00.95.69h4.162c.969 0 1.371 1.24.588 1.81l-3.367 2.447a1 1 0 00-.364 1.118l1.287 3.957c.3.921-.755 1.688-1.54 1.118l-3.367-2.447a1 1 0 00-1.176 0l-3.367 2.447c-.784.57-1.838-.197-1.539-1.118l1.287-3.957a1 1 0 00-.364-1.118L2.063 9.384c-.783-.57-.38-1.81.588-1.81h4.162a1 1 0 00.95-.69l1.286-3.957z" />
                  </svg>
                </button>
              ))}
            </div>

            <textarea
              rows={3}
              maxLength={1000}
              value={comment}
              onChange={(e) => setComment(e.target.value)}
              placeholder="Chia sẻ cảm nhận về hương vị, phần ăn, tốc độ giao hàng..."
              className="fh-input resize-none bg-white text-sm"
            />

            <div className="flex flex-wrap items-center justify-between gap-2">
              <span className="text-xs text-gray-400">{comment.length}/1000 ký tự</span>
              <button
                type="submit"
                disabled={submitting}
                className="fh-btn-primary px-5 py-2.5 text-xs uppercase"
              >
                {submitting
                  ? 'Đang gửi...'
                  : myExistingReview
                    ? 'Cập nhật đánh giá'
                    : 'Gửi đánh giá'}
              </button>
            </div>
          </form>
        )}
      </div>

      {/* Bộ lọc nhanh theo số sao */}
      {totalReviews > 0 && (
        <div className="mt-5 flex items-center gap-2 overflow-x-auto pb-1">
          {[0, 5, 4, 3, 2, 1].map((star) => {
            const count =
              star === 0
                ? totalReviews
                : Number(summary.ratingCounts?.[star] || summary.ratingCounts?.[String(star)] || 0);
            const active = filterStar === star;
            return (
              <button
                key={star}
                type="button"
                onClick={() => setFilterStar(star)}
                className={`whitespace-nowrap rounded-full border px-3 py-1 text-xs font-bold transition ${
                  active
                    ? 'border-[#F47721] bg-[#F47721] text-white'
                    : 'border-[#F4E5D7] bg-white text-[#262626] hover:border-[#F47721] hover:text-[#F47721]'
                }`}
              >
                {star === 0 ? `Tất cả (${count})` : `${star} ★ (${count})`}
              </button>
            );
          })}
        </div>
      )}

      {/* Danh sách bình luận */}
      <div className="mt-5 divide-y divide-gray-100">
        {loading ? (
          <div className="space-y-3 py-4">
            <div className="h-16 animate-pulse rounded-xl bg-[#FFF8F0]" />
            <div className="h-16 animate-pulse rounded-xl bg-[#FFF8F0]" />
          </div>
        ) : filteredReviews.length === 0 ? (
          <div className="py-8 text-center text-sm text-gray-500">
            {totalReviews === 0
              ? 'Chưa có bình luận nào. Hãy là người đầu tiên đánh giá món ăn này!'
              : `Không có đánh giá ${filterStar} sao nào cho món ăn này.`}
          </div>
        ) : (
          filteredReviews.map((review) => {
            const canDelete =
              isAuthenticated &&
              (Number(review.userId) === Number(user?.id) || isAdmin);
            const initial = (review.userName || 'K').trim().charAt(0).toUpperCase();

            return (
              <article key={review.id} className="flex gap-3.5 py-4">
                {review.userAvatar ? (
                  <img
                    src={resolveImageUrl(review.userAvatar)}
                    alt={review.userName}
                    className="h-10 w-10 shrink-0 rounded-full border border-[#F4E5D7] object-cover"
                  />
                ) : (
                  <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-full bg-[#FFF0E5] text-sm font-extrabold text-[#F47721]">
                    {initial}
                  </div>
                )}

                <div className="min-w-0 flex-1">
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <div className="flex flex-wrap items-center gap-2">
                      <span className="text-sm font-bold text-[#262626]">{review.userName}</span>
                      <StarRow value={review.rating} size="h-3.5 w-3.5" />
                    </div>

                    <div className="flex items-center gap-2">
                      <span className="text-[11px] text-gray-400">
                        {formatReviewDate(review.updatedAt || review.createdAt)}
                      </span>
                      {canDelete && (
                        <button
                          type="button"
                          disabled={deletingId === review.id}
                          onClick={() => handleDelete(review.id)}
                          title="Xóa đánh giá"
                          className="rounded-lg p-1 text-gray-400 transition hover:bg-red-50 hover:text-red-500 disabled:opacity-40"
                        >
                          <TrashIcon className="h-4 w-4" />
                        </button>
                      )}
                    </div>
                  </div>

                  <p className="mt-1.5 whitespace-pre-line break-words text-sm leading-relaxed text-gray-700">
                    {review.comment}
                  </p>
                </div>
              </article>
            );
          })
        )}
      </div>
    </section>
  );
}
