# 🚀 IndianTradeMart - Render + Vercel Deployment Guide

Complete setup guide for deploying backend on Render and frontend on Vercel with full integration.

## 📋 Overview

- **Backend**: Spring Boot on Render (PostgreSQL + Redis Cloud)
- **Frontend**: React/Next.js on Vercel
- **Database**: PostgreSQL on Render
- **Cache**: Redis Cloud (Free tier)
- **Files**: Cloudinary for image uploads
- **Payments**: Razorpay integration
- **Email**: Gmail SMTP

## 🎯 Step 1: Backend Deployment on Render

### 1.1 Repository Setup
```bash
# Push your code to GitHub (if not already done)
git add .
git commit -m "Render deployment ready with PostgreSQL support"
git push origin main
```

### 1.2 Create Render Account
1. Go to [https://render.com](https://render.com)
2. Sign up with GitHub
3. Connect your repository

### 1.3 Create PostgreSQL Database
1. Go to Render Dashboard → New → PostgreSQL
2. Configure:
   - **Name**: `indiantrademart-db`
   - **Database**: `indiantrademart`
   - **User**: `indiantrademart_user`
   - **Region**: Oregon (US West)
   - **Plan**: Starter ($7/month)

3. After creation, note down:
   - Internal Database URL
   - External Database URL
   - Username and Password

### 1.4 Create Redis Cloud Account
1. Go to [https://redislabs.com](https://redislabs.com)
2. Create free account (30MB free)
3. Create new database
4. Note down:
   - Endpoint (host:port)
   - Password

### 1.5 Deploy Backend Service
1. Go to Render Dashboard → New → Web Service
2. Connect your GitHub repository
3. Configure:
   - **Name**: `indiantrademart-backend`
   - **Region**: Oregon (US West)
   - **Branch**: `main`
   - **Runtime**: Docker
   - **Plan**: Starter ($7/month)

### 1.6 Environment Variables
Set these in Render Dashboard:

#### Database Configuration
```
DATABASE_URL=postgresql://indiantrademart_user:password@dpg-xxx.oregon-postgres.render.com/indiantrademart
SPRING_DATASOURCE_USERNAME=indiantrademart_user
SPRING_DATASOURCE_PASSWORD=your_password
```

#### Redis Configuration
```
REDIS_URL=redis-xxx.cloud.redislabs.com
REDIS_PORT=12345
REDIS_PASSWORD=your_redis_password
```

#### JWT & Security
```
JWT_SECRET=your-super-secret-jwt-key-minimum-32-characters
CORS_ALLOWED_ORIGINS=https://indiantrademart.vercel.app,https://admin-indiantrademart.vercel.app,http://localhost:3000
```

#### Email Configuration
```
MAIL_USERNAME=your.email@gmail.com
MAIL_PASSWORD=your-app-password
```

#### Payment Gateway
```
RAZORPAY_KEY_ID=rzp_test_your_key_id
RAZORPAY_KEY_SECRET=your_key_secret
```

#### File Upload (Cloudinary)
```
CLOUDINARY_URL=cloudinary://api_key:api_secret@cloud_name
```

### 1.7 Deploy
1. Click "Deploy"
2. Wait for deployment (5-10 minutes)
3. Your backend will be available at: `https://indiantrademart-backend.onrender.com`

## 🎯 Step 2: Frontend Deployment on Vercel

### 2.1 Frontend Repository Setup
Create a separate repository for frontend or use existing one.

### 2.2 Create Next.js Configuration
Create `next.config.js`:
```javascript
/** @type {import('next').NextConfig} */
const nextConfig = {
  env: {
    NEXT_PUBLIC_API_URL: process.env.NEXT_PUBLIC_API_URL,
    NEXT_PUBLIC_RAZORPAY_KEY_ID: process.env.NEXT_PUBLIC_RAZORPAY_KEY_ID,
  },
  async rewrites() {
    return [
      {
        source: '/api/:path*',
        destination: `${process.env.NEXT_PUBLIC_API_URL}/api/:path*`,
      },
    ];
  },
  async headers() {
    return [
      {
        source: '/(.*)',
        headers: [
          {
            key: 'X-Content-Type-Options',
            value: 'nosniff',
          },
          {
            key: 'X-Frame-Options',
            value: 'DENY',
          },
          {
            key: 'X-XSS-Protection',
            value: '1; mode=block',
          },
        ],
      },
    ];
  },
};

module.exports = nextConfig;
```

### 2.3 Create API Service
Create `lib/api.js`:
```javascript
const API_BASE_URL = process.env.NEXT_PUBLIC_API_URL || 'https://indiantrademart-backend.onrender.com';

class ApiService {
  constructor() {
    this.baseURL = API_BASE_URL;
    this.token = null;
  }

  setToken(token) {
    this.token = token;
    if (typeof window !== 'undefined') {
      localStorage.setItem('authToken', token);
    }
  }

  getToken() {
    if (this.token) return this.token;
    if (typeof window !== 'undefined') {
      return localStorage.getItem('authToken');
    }
    return null;
  }

  async request(endpoint, options = {}) {
    const url = `${this.baseURL}${endpoint}`;
    const token = this.getToken();
    
    const config = {
      headers: {
        'Content-Type': 'application/json',
        ...(token && { Authorization: `Bearer ${token}` }),
        ...options.headers,
      },
      ...options,
    };

    try {
      const response = await fetch(url, config);
      
      if (!response.ok) {
        throw new Error(`HTTP error! status: ${response.status}`);
      }
      
      return await response.json();
    } catch (error) {
      console.error('API request failed:', error);
      throw error;
    }
  }

  // Authentication
  async login(credentials) {
    return this.request('/auth/login', {
      method: 'POST',
      body: JSON.stringify(credentials),
    });
  }

  async register(userData) {
    return this.request('/auth/register', {
      method: 'POST',
      body: JSON.stringify(userData),
    });
  }

  // Users
  async getUsers() {
    return this.request('/api/users');
  }

  // Products
  async getProducts(params = {}) {
    const queryString = new URLSearchParams(params).toString();
    return this.request(`/api/products${queryString ? '?' + queryString : ''}`);
  }

  async getProduct(id) {
    return this.request(`/api/products/${id}`);
  }

  // Orders
  async createOrder(orderData) {
    return this.request('/api/orders', {
      method: 'POST',
      body: JSON.stringify(orderData),
    });
  }

  // Payments
  async createPayment(paymentData) {
    return this.request('/api/payments/create', {
      method: 'POST',
      body: JSON.stringify(paymentData),
    });
  }

  async verifyPayment(verificationData) {
    return this.request('/api/payments/verify', {
      method: 'POST',
      body: JSON.stringify(verificationData),
    });
  }
}

export default new ApiService();
```

### 2.4 Deploy to Vercel
1. Go to [https://vercel.com](https://vercel.com)
2. Sign up with GitHub
3. Import your frontend repository
4. Configure:
   - **Framework**: Next.js (auto-detected)
   - **Build Command**: `npm run build`
   - **Output Directory**: `.next`

### 2.5 Environment Variables on Vercel
Set these in Vercel Dashboard:

```
NEXT_PUBLIC_API_URL=https://indiantrademart-backend.onrender.com
NEXT_PUBLIC_RAZORPAY_KEY_ID=rzp_test_your_key_id
NEXT_PUBLIC_APP_NAME=IndianTradeMart
NEXT_PUBLIC_APP_URL=https://indiantrademart.vercel.app
```

### 2.6 Custom Domains (Optional)
1. Buy domain from any provider
2. Add to Vercel: Settings → Domains
3. Update DNS records as instructed
4. Add SSL certificate (automatic)

## 🎯 Step 3: Integration Testing

### 3.1 Health Check
Test backend health:
```bash
curl https://indiantrademart-backend.onrender.com/actuator/health
```

Expected response:
```json
{
  "status": "UP",
  "components": {
    "db": {"status": "UP"},
    "redis": {"status": "UP"}
  }
}
```

### 3.2 API Testing
Test authentication:
```bash
curl -X POST https://indiantrademart-backend.onrender.com/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username":"test@example.com","password":"password"}'
```

### 3.3 Frontend Testing
1. Visit your Vercel URL
2. Test user registration/login
3. Test product browsing
4. Test payment flow

## 🎯 Step 4: Additional Integrations

### 4.1 Cloudinary Setup
1. Create account at [https://cloudinary.com](https://cloudinary.com)
2. Get your cloud name, API key, and API secret
3. Add to Render environment variables:
   ```
   CLOUDINARY_URL=cloudinary://api_key:api_secret@cloud_name
   ```

### 4.2 Email Setup
1. Enable 2FA on Gmail
2. Generate App Password
3. Add to Render:
   ```
   MAIL_USERNAME=your.email@gmail.com
   MAIL_PASSWORD=your_16_character_app_password
   ```

### 4.3 Razorpay Setup
1. Create Razorpay account
2. Get test/live keys
3. Add to both Render and Vercel
4. Configure webhooks pointing to your Render URL

## 🎯 Step 5: Monitoring & Optimization

### 5.1 Backend Monitoring
- Check Render logs for errors
- Monitor database performance
- Set up uptime monitoring

### 5.2 Frontend Monitoring
- Use Vercel Analytics
- Monitor Core Web Vitals
- Set up error tracking

### 5.3 Performance Optimization
- Enable Render CDN
- Use Vercel Edge Functions
- Optimize images with Cloudinary
- Enable caching headers

## 💰 Cost Breakdown

### Monthly Costs:
- **Render Backend**: $7/month (Starter plan)
- **Render PostgreSQL**: $7/month (Starter plan)
- **Redis Cloud**: Free (30MB)
- **Vercel Frontend**: Free (Hobby plan)
- **Cloudinary**: Free (25GB/month)
- **Total**: ~$14/month

### Upgrade Path:
- Scale Render backend as needed
- Upgrade Redis for more memory
- Use Vercel Pro for advanced features
- Add monitoring services

## 🚀 Final URLs

After successful deployment:
- **Backend API**: `https://indiantrademart-backend.onrender.com`
- **Frontend**: `https://indiantrademart.vercel.app`
- **Admin Panel**: `https://admin-indiantrademart.vercel.app`
- **API Documentation**: `https://indiantrademart-backend.onrender.com/swagger-ui.html`

## 🎉 You're Live!

Congratulations! Your IndianTradeMart platform is now live with:
- ✅ Scalable backend on Render
- ✅ Fast frontend on Vercel
- ✅ PostgreSQL database
- ✅ Redis caching
- ✅ File uploads via Cloudinary
- ✅ Payment processing with Razorpay
- ✅ Email notifications
- ✅ Full API integration

Your platform is ready to handle production traffic! 🎯