# Complete Backend API Endpoints Mapping

Based on analysis of Spring Boot controllers, here are ALL the available API endpoints:

## 🔐 AUTHENTICATION ENDPOINTS (`/api/auth`)
- POST `/api/auth/register` - User registration
- POST `/api/auth/vendor/register` - Vendor registration  
- POST `/api/auth/admin/register` - Admin registration
- POST `/api/auth/support/register` - Support registration
- POST `/api/auth/cto/register` - CTO registration
- POST `/api/auth/data-entry/register` - Data entry registration
- POST `/api/auth/login` - User login
- POST `/api/auth/admin/login` - Admin login
- POST `/api/auth/buyer/login` - Buyer login
- POST `/api/auth/seller/login` - Seller login
- POST `/api/auth/vendor/login` - Vendor login (NOT FOUND IN BACKEND)
- POST `/api/auth/support/login` - Support login
- POST `/api/auth/cto/login` - CTO login  
- POST `/api/auth/data-entry/login` - Data entry login
- POST `/api/auth/verify-otp` - OTP verification
- POST `/api/auth/verify` - Alternative OTP verification
- POST `/api/auth/login-otp` - Login with OTP
- POST `/api/auth/forgot-password` - Forgot password
- POST `/api/auth/verify-forgot-password-otp` - Verify forgot password OTP
- POST `/api/auth/set-password` - Set new password
- POST `/api/auth/change-password` - Change password
- PUT `/api/auth/profile` - Update profile
- GET `/api/auth/profile` - Get profile
- POST `/api/auth/check-email-role` - Check email role
- GET `/api/auth/debug/user/{email}` - Debug user

## 🏪 VENDOR ENDPOINTS (`/api/vendor`)
- GET `/api/vendor/products` - Get vendor products
- POST `/api/vendor/products` - Create product
- PUT `/api/vendor/products/{id}` - Update product  
- DELETE `/api/vendor/products/{id}` - Delete product
- GET `/api/vendor/orders` - Get vendor orders
- PATCH `/api/vendor/orders/{id}/status` - Update order status
- GET `/api/vendor/inquiries` - Get vendor inquiries
- POST `/api/vendor/inquiries/{id}/quote` - Respond to inquiry
- GET `/api/vendor/analytics` - Get vendor analytics
- GET `/api/vendor/dashboard/analytics` - Dashboard analytics
- GET `/api/vendor/company/profile` - Get company profile
- PUT `/api/vendor/company/profile` - Update company profile

## 🛍️ BUYER/USER ENDPOINTS (`/api`)
### Products
- GET `/api/products` - Get all products
- GET `/api/products/{id}` - Get product by ID
- GET `/api/products/featured` - Get featured products
- GET `/api/products/search` - Search products
- GET `/api/products/category/{categoryId}` - Get products by category
- GET `/api/products/vendor/{vendorId}` - Get products by vendor

### Cart
- GET `/api/cart` - Get user cart
- POST `/api/cart/add` - Add to cart
- PUT `/api/cart/item/{cartItemId}` - Update cart item
- DELETE `/api/cart/item/{cartItemId}` - Remove from cart
- DELETE `/api/cart/clear` - Clear cart

### Wishlist  
- GET `/api/wishlist/my-wishlist` - Get user wishlist
- POST `/api/wishlist/add/{productId}` - Add to wishlist
- DELETE `/api/wishlist/remove/{productId}` - Remove from wishlist
- GET `/api/wishlist/count` - Get wishlist count

### Orders
- GET `/api/orders/my-orders` - Get user orders
- GET `/api/orders/{orderId}` - Get order by ID
- GET `/api/orders/number/{orderNumber}` - Get order by number
- POST `/api/orders/checkout` - Create order/checkout
- PUT `/api/orders/{orderId}/status` - Update order status

### Inquiries
- GET `/api/inquiries` - Get all inquiries
- POST `/api/inquiries` - Create inquiry
- GET `/api/inquiries/my-inquiries` - Get user inquiries
- GET `/api/inquiries/vendor-inquiries` - Get vendor inquiries
- PUT `/api/inquiries/{id}/resolve` - Mark inquiry as resolved

## 📂 CATEGORIES ENDPOINTS (`/api/categories`)
- GET `/api/categories` - Get all categories
- POST `/api/categories` - Create category
- PUT `/api/categories/{id}` - Update category
- DELETE `/api/categories/{id}` - Delete category
- GET `/api/categories/{parentId}/subcategories` - Get subcategories
- GET `/api/categories/hierarchy` - Get category hierarchy
- GET `/api/categories/active` - Get active categories
- PATCH `/api/categories/{id}/visibility` - Update visibility

## 👥 USER MANAGEMENT (`/api/users`)
- GET `/api/users` - Get all users
- GET `/api/users/{id}` - Get user by ID
- PUT `/api/users/{id}` - Update user
- DELETE `/api/users/{id}` - Delete user
- GET `/api/users/email/{email}` - Get user by email
- GET `/api/users/phone/{phone}` - Get user by phone
- GET `/api/users/role/{role}` - Get users by role
- GET `/api/users/exists/email/{email}` - Check if email exists
- GET `/api/users/exists/phone/{phone}` - Check if phone exists

## 🏢 COMPANY ENDPOINTS (`/api/v1/companies`)
- GET `/api/v1/companies` - Get all companies
- POST `/api/v1/companies` - Create company
- GET `/api/v1/companies/{id}` - Get company by ID
- PUT `/api/v1/companies/{id}` - Update company
- DELETE `/api/v1/companies/{id}` - Delete company
- GET `/api/v1/companies/search` - Search companies

## 🔧 ADMIN ENDPOINTS (`/api/admin`)
### Users & Vendors
- GET `/api/admin/vendors` - Get all vendors
- PUT `/admin/vendor/{vendorId}/type` - Update vendor type

### Categories  
- GET `/api/admin/categories` - Get admin categories
- POST `/api/admin/categories` - Create category
- PUT `/api/admin/categories/{categoryId}` - Update category
- DELETE `/api/admin/categories/{categoryId}` - Delete category

### Analytics
- GET `/api/admin/analytics/dashboard` - Admin dashboard stats
- GET `/api/admin/analytics/users` - User analytics
- GET `/api/admin/analytics/vendors` - Vendor analytics
- GET `/api/admin/analytics/products` - Product analytics

## 📊 ANALYTICS ENDPOINTS (`/api/analytics`)
- GET `/api/analytics/dashboard` - Dashboard analytics
- GET `/api/analytics/vendor/{vendorId}` - Vendor analytics
- GET `/api/analytics/system-metrics` - System metrics

## 💳 PAYMENT ENDPOINTS (`/api/payments`)
- POST `/api/payments` - Create payment
- GET `/api/payments/vendor/{vendorId}` - Get vendor payments
- GET `/api/payments/subscription-plans` - Get subscription plans
- POST `/api/webhook/razorpay` - Razorpay webhook

## 🎫 SUPPORT ENDPOINTS (`/api/support`)
- POST `/api/support/tickets` - Create support ticket
- GET `/api/support/tickets/{id}` - Get support ticket
- PUT `/api/support/tickets/{id}` - Update support ticket

## 🌐 HEALTH & SYSTEM (`/api`)
- GET `/api/health` - Health check
- GET `/api/info` - API info  
- GET `/api/system` - System info
- GET `/status` - Status check

## 📄 FILE UPLOAD (`/api/files`)
- POST `/api/files/upload` - Upload file
- DELETE `/api/files/delete` - Delete file
- GET `/api/files/download` - Download file

## 🏪 DIRECTORY/SERVICE PROVIDERS (`/api/directory`)
- GET `/api/directory/search` - Search service providers
- GET `/api/directory/providers/{id}` - Get service provider
- POST `/api/directory/contact` - Contact service provider