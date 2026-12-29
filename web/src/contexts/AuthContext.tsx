import { createContext, useContext, useEffect, useState, ReactNode } from "react";
import { supabase } from "../lib/supabase";
import { ModuleKey, ModulePermission, Profile } from "../lib/types";

interface AuthContextValue {
  profile: Profile | null;
  permissions: Record<string, ModulePermission>;
  loading: boolean;
  darkMode: boolean;
  toggleDarkMode: () => void;
  can: (module: ModuleKey, action?: "view" | "create" | "edit" | "delete") => boolean;
  refreshProfile: () => Promise<void>;
  signOut: () => Promise<void>;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [profile, setProfile] = useState<Profile | null>(null);
  const [permissions, setPermissions] = useState<Record<string, ModulePermission>>({});
  const [loading, setLoading] = useState(true);
  const [darkMode, setDarkMode] = useState(() => {
    const saved = localStorage.getItem("skylark_theme");
    return saved ? saved === "dark" : true;
  });

  useEffect(() => {
    document.documentElement.classList.toggle("dark", darkMode);
    localStorage.setItem("skylark_theme", darkMode ? "dark" : "light");
  }, [darkMode]);

  const loadUser = async () => {
    try {
      const { data: sessionRes } = await supabase.auth.getSession();
      const uid = sessionRes.session?.user?.id;
      if (!uid) {
        setProfile(null);
        setPermissions({});
        return;
      }

      const { data: prof } = await supabase
        .from("profiles")
        .select("*")
        .eq("id", uid)
        .single();

      if (!prof || !prof.is_active || prof.role === "tv") {
        await supabase.auth.signOut();
        setProfile(null);
        setPermissions({});
        return;
      }

      setProfile(prof as Profile);

      // Load per-module permissions (graceful if 0008 hasn't been applied yet)
      const { data: perms } = await supabase
        .from("user_module_permissions")
        .select("*")
        .eq("profile_id", uid);

      const map: Record<string, ModulePermission> = {};
      if (perms) {
        for (const p of perms as ModulePermission[]) {
          map[p.module_key] = p;
        }
      }
      setPermissions(map);
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadUser();
    const { data: sub } = supabase.auth.onAuthStateChange(() => {
      loadUser();
    });
    return () => sub.subscription.unsubscribe();
  }, []);

  const can = (module: ModuleKey, action: "view" | "create" | "edit" | "delete" = "view") => {
    if (!profile || !profile.is_active) return false;
    if (profile.role === "admin") return true;
    const perm = permissions[module];
    if (!perm) return false;
    if (action === "view") return perm.can_view;
    if (action === "create") return perm.can_create;
    if (action === "edit") return perm.can_edit;
    return perm.can_delete;
  };

  const signOut = async () => {
    await supabase.auth.signOut();
    setProfile(null);
    setPermissions({});
  };

  return (
    <AuthContext.Provider
      value={{
        profile,
        permissions,
        loading,
        darkMode,
        toggleDarkMode: () => setDarkMode((d) => !d),
        can,
        refreshProfile: loadUser,
        signOut,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error("useAuth must be used inside AuthProvider");
  return ctx;
}
