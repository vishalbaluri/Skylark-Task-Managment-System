import { useEffect, useState } from "react";
import { ShieldCheck, X } from "lucide-react";
import { AppLayout } from "../components/AppLayout";
import { supabase } from "../lib/supabase";
import { ALL_MODULES, ModuleKey, ModulePermission, Profile } from "../lib/types";

export function UsersAccessPage() {
  const [users, setUsers] = useState<Profile[]>([]);
  const [selected, setSelected] = useState<Profile | null>(null);
  const [perms, setPerms] = useState<Record<ModuleKey, ModulePermission>>({} as Record<ModuleKey, ModulePermission>);
  const [saving, setSaving] = useState(false);

  const loadUsers = async () => {
    const { data } = await supabase.from("profiles").select("*").neq("role", "tv").order("display_name");
    setUsers((data as Profile[]) || []);
  };

  useEffect(() => {
    loadUsers();
  }, []);

  const openPerms = async (u: Profile) => {
    setSelected(u);
    const { data } = await supabase
      .from("user_module_permissions")
      .select("*")
      .eq("profile_id", u.id);

    const map = {} as Record<ModuleKey, ModulePermission>;
    for (const m of ALL_MODULES) {
      const existing = (data as ModulePermission[] | null)?.find((p) => p.module_key === m.key);
      map[m.key] = existing || {
        profile_id: u.id,
        module_key: m.key,
        can_view: false,
        can_create: false,
        can_edit: false,
        can_delete: false,
      };
    }
    setPerms(map);
  };

  const toggleAccess = (key: ModuleKey, access: boolean) => {
    setPerms((prev) => ({
      ...prev,
      [key]: {
        ...prev[key],
        can_view: access,
        can_create: access,
        can_edit: access,
        can_delete: false,
      },
    }));
  };

  const savePerms = async () => {
    if (!selected) return;
    setSaving(true);
    try {
      const rows = Object.values(perms).map((p) => ({
        profile_id: selected.id,
        module_key: p.module_key,
        can_view: p.can_view,
        can_create: p.can_create,
        can_edit: p.can_edit,
        can_delete: p.can_delete,
      }));
      const { error } = await supabase
        .from("user_module_permissions")
        .upsert(rows, { onConflict: "profile_id,module_key" });
      if (error) throw error;
      setSelected(null);
    } finally {
      setSaving(false);
    }
  };

  return (
    <AppLayout title="Users & Department Access Levels">
      <div className="card overflow-hidden">
        <div className="overflow-x-auto">
          <table className="w-full text-left text-sm">
            <thead className="bg-slate-50 text-xs uppercase text-slate-500 dark:bg-slate-800/60 dark:text-slate-400">
              <tr>
                <th className="px-4 py-3">Name</th>
                <th className="px-4 py-3">Email</th>
                <th className="px-4 py-3">Role</th>
                <th className="px-4 py-3">Department / Designation</th>
                <th className="px-4 py-3">Status</th>
                <th className="px-4 py-3 text-right">Access Levels</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-200 dark:divide-slate-800">
              {users.map((u) => (
                <tr key={u.id} className="hover:bg-slate-50 dark:hover:bg-slate-800/40">
                  <td className="px-4 py-2.5 font-semibold">{u.display_name}</td>
                  <td className="px-4 py-2.5 text-xs text-slate-500">{u.email}</td>
                  <td className="px-4 py-2.5 uppercase text-xs font-semibold">{u.role}</td>
                  <td className="px-4 py-2.5 text-xs">
                    {u.department || "—"} {u.designation ? `· ${u.designation}` : ""}
                  </td>
                  <td className="px-4 py-2.5">
                    <span className={`rounded-full px-2.5 py-0.5 text-xs font-semibold ${u.is_active ? "bg-emerald-500/15 text-emerald-500" : "bg-red-500/15 text-red-500"}`}>
                      {u.is_active ? "Active" : "Inactive"}
                    </span>
                  </td>
                  <td className="px-4 py-2.5 text-right">
                    {u.role === "admin" ? (
                      <span className="text-xs text-slate-400">Full Access</span>
                    ) : (
                      <button onClick={() => openPerms(u)} className="btn-secondary !py-1.5 !px-3 !text-xs">
                        <ShieldCheck className="h-3.5 w-3.5" /> Configure
                      </button>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>

      {selected && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/60 p-4">
          <div className="card w-full max-w-lg p-6">
            <div className="mb-4 flex items-center justify-between">
              <div>
                <h2 className="text-lg font-bold">Access Levels: {selected.display_name}</h2>
                <p className="text-xs text-slate-500">Toggle Access / NO-Access per department module (NIYAM Slide 6)</p>
              </div>
              <button onClick={() => setSelected(null)} className="rounded p-1 hover:bg-slate-200 dark:hover:bg-slate-800">
                <X className="h-5 w-5" />
              </button>
            </div>
            <div className="divide-y divide-slate-200 dark:divide-slate-800 max-h-[60vh] overflow-y-auto">
              {ALL_MODULES.map((m) => {
                const active = perms[m.key]?.can_view ?? false;
                return (
                  <div key={m.key} className="flex items-center justify-between py-2.5 text-sm">
                    <div>
                      <p className="font-semibold">{m.label}</p>
                      <p className="text-xs text-slate-500">{m.description}</p>
                    </div>
                    <div className="flex items-center gap-3 text-xs">
                      <label className="flex items-center gap-1 cursor-pointer">
                        <input
                          type="radio"
                          name={`perm-${m.key}`}
                          checked={active}
                          onChange={() => toggleAccess(m.key, true)}
                        />
                        Access
                      </label>
                      <label className="flex items-center gap-1 cursor-pointer">
                        <input
                          type="radio"
                          name={`perm-${m.key}`}
                          checked={!active}
                          onChange={() => toggleAccess(m.key, false)}
                        />
                        NO-Access
                      </label>
                    </div>
                  </div>
                );
              })}
            </div>
            <div className="mt-5 flex justify-end gap-2">
              <button onClick={() => setSelected(null)} className="btn-secondary">Cancel</button>
              <button onClick={savePerms} disabled={saving} className="btn-primary">
                {saving ? "Saving…" : "Save Permissions"}
              </button>
            </div>
          </div>
        </div>
      )}
    </AppLayout>
  );
}
