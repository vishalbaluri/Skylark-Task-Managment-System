import { FormEvent, useState } from "react";
import { useNavigate } from "react-router-dom";
import { Lock, Mail, ArrowRight, Loader2 } from "lucide-react";
import { supabase } from "../lib/supabase";
import { COMPANY_BRANDING } from "../lib/branding";

export function LoginPage() {
  const navigate = useNavigate();
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [info, setInfo] = useState<string | null>(null);

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setError(null);
    setInfo(null);
    setLoading(true);
    try {
      const { data, error: signErr } = await supabase.auth.signInWithPassword({
        email: email.trim().toLowerCase(),
        password,
      });
      if (signErr) throw signErr;
      const uid = data.user?.id;
      if (!uid) throw new Error("Login succeeded but no user ID returned.");
      const { data: prof } = await supabase
        .from("profiles")
        .select("role, is_active")
        .eq("id", uid)
        .single();
      if (!prof || !prof.is_active) {
        await supabase.auth.signOut();
        throw new Error("Your account is deactivated. Contact an administrator.");
      }
      if (prof.role === "tv") {
        await supabase.auth.signOut();
        throw new Error("TV display accounts cannot sign in to the web portal.");
      }
      navigate("/");
    } catch (err) {
      setError(err instanceof Error ? err.message : "Sign in failed");
    } finally {
      setLoading(false);
    }
  };

  const handleReset = async () => {
    if (!email.trim()) {
      setError("Enter your work email first to receive a reset link.");
      return;
    }
    setError(null);
    setInfo(null);
    const { error: resetErr } = await supabase.auth.resetPasswordForEmail(
      email.trim().toLowerCase(),
    );
    if (resetErr) setError(resetErr.message);
    else setInfo("Password reset link sent to your email.");
  };

  return (
    <div className="min-h-screen flex items-center justify-center bg-gradient-to-br from-slate-950 via-slate-900 to-cyan-950 p-4">
      <div className="w-full max-w-md rounded-2xl border border-slate-800 bg-slate-900/90 p-8 shadow-2xl backdrop-blur">
        <div className="flex flex-col items-center text-center mb-8">
          <img
            src={COMPANY_BRANDING.logoUrl}
            alt="Skylark Embedded Systems"
            className="h-16 w-16 rounded-2xl object-cover shadow-lg ring-2 ring-cyan-500/40 mb-4"
          />
          <h1 className="text-2xl font-bold text-white">{COMPANY_BRANDING.appTitle}</h1>
          <p className="mt-1 text-sm text-slate-400">{COMPANY_BRANDING.name}</p>
          <p className="mt-1 text-xs text-cyan-400">{COMPANY_BRANDING.subtitle}</p>
        </div>

        <form onSubmit={handleSubmit} className="space-y-4">
          <div>
            <label className="mb-1.5 block text-xs font-medium text-slate-300">Work Email</label>
            <div className="relative">
              <Mail className="absolute left-3 top-2.5 h-4 w-4 text-slate-500" />
              <input
                type="email"
                required
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                placeholder="you@skylarkembedded.com"
                className="w-full rounded-lg border border-slate-700 bg-slate-950 py-2.5 pl-10 pr-3 text-sm text-white placeholder-slate-500 focus:border-cyan-500 focus:outline-none focus:ring-2 focus:ring-cyan-500/20"
              />
            </div>
          </div>

          <div>
            <label className="mb-1.5 block text-xs font-medium text-slate-300">Password</label>
            <div className="relative">
              <Lock className="absolute left-3 top-2.5 h-4 w-4 text-slate-500" />
              <input
                type="password"
                required
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                placeholder="••••••••"
                className="w-full rounded-lg border border-slate-700 bg-slate-950 py-2.5 pl-10 pr-3 text-sm text-white placeholder-slate-500 focus:border-cyan-500 focus:outline-none focus:ring-2 focus:ring-cyan-500/20"
              />
            </div>
          </div>

          {error && (
            <div className="rounded-lg border border-red-500/40 bg-red-500/10 px-3 py-2 text-xs text-red-300">
              {error}
            </div>
          )}
          {info && (
            <div className="rounded-lg border border-emerald-500/40 bg-emerald-500/10 px-3 py-2 text-xs text-emerald-300">
              {info}
            </div>
          )}

          <button
            type="submit"
            disabled={loading}
            className="flex w-full items-center justify-center gap-2 rounded-lg bg-cyan-600 py-2.5 text-sm font-semibold text-white shadow-lg transition hover:bg-cyan-500 disabled:opacity-50"
          >
            {loading ? <Loader2 className="h-4 w-4 animate-spin" /> : <ArrowRight className="h-4 w-4" />}
            Sign In
          </button>
        </form>

        <div className="mt-5 flex items-center justify-between text-xs text-slate-400">
          <button type="button" onClick={handleReset} className="hover:text-cyan-400 transition">
            Forgot password?
          </button>
          <span>GST: {COMPANY_BRANDING.gstNo}</span>
        </div>
      </div>
    </div>
  );
}
